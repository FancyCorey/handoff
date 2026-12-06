package dev.handoff.app.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import dev.handoff.core.mesh.transport.SoundSession
import dev.handoff.core.mesh.transport.SoundSink
import dev.handoff.core.model.PeerId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The hub's side of "play through phone": sound from linked devices plays here, mixed with this
 * phone's own, into the headphones connected here. docs/DESIGN.md, "The phone as the hub".
 *
 * - It only takes sound while headphones (or a car) are connected here, and stops every source
 *   when they go: the sound must never come out of the phone's speaker by surprise.
 * - Nothing asks for audio focus, so the phone's own music keeps playing and Android mixes both.
 * - The volume keys set this phone's media level, which scales everything; each source's
 *   [Source.percent] is its level compared with that ("as loud as this phone" at 100%).
 * - During a call the sources follow *Music on calls*: turned down with the media level, paused
 *   ([pausedForCall]), or left alone.
 *
 * Latency is kept short and steady as on Windows: playback starts once [START_MS] is buffered,
 * and frames that don't fit the [MAX_MS] buffer are dropped.
 */
class HubMixer(context: Context, private val nameOf: (PeerId) -> String?) : SoundSink {
    data class Source(val peerId: PeerId, val name: String, val percent: Int)

    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val sessions = mutableMapOf<PeerId, Session>()
    /** Each device's level, kept while Handoff runs so it comes back the same next time. */
    private val levels = mutableMapOf<PeerId, Int>()

    private val _sources = MutableStateFlow<List<Source>>(emptyList())
    val sources: StateFlow<List<Source>> = _sources.asStateFlow()

    private val _output = MutableStateFlow(privateOutput())

    /** The headphones (or car) the mixed sound plays in, by name; null while there are none. */
    val output: StateFlow<String?> = _output.asStateFlow()

    private val _pausedForCall = MutableStateFlow(false)

    /** Every source is held because a call is on and *Music on calls* says pause. */
    val pausedForCall: StateFlow<Boolean> = _pausedForCall.asStateFlow()

    init {
        audio.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                _output.value = privateOutput()
            }

            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                _output.value = privateOutput()
                if (_output.value == null) stopAll()
            }
        }, main)
    }

    @Synchronized
    override fun open(from: PeerId, sampleRate: Int, channels: Int): SoundSession? {
        if (sampleRate !in 8_000..96_000 || channels !in 1..2) return null
        if (privateOutput() == null) return null // no headphones here: refuse rather than play out loud
        sessions.remove(from)?.end()
        val mask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val bytesPerMs = sampleRate * channels * 2 / 1000
        val min = AudioTrack.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(mask).build(),
                )
                .setBufferSizeInBytes(maxOf(min, bytesPerMs * MAX_MS))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return null
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        val level = levels[from] ?: 100
        track.setVolume(level / 100f)
        val session = Session(from, track, bytesPerMs, channels * 2)
        sessions[from] = session
        publish()
        return session
    }

    /** The level of [peerId]'s sound, 0–100% of this phone's. */
    @Synchronized
    fun setLevel(peerId: PeerId, percent: Int) {
        val p = percent.coerceIn(0, 100)
        levels[peerId] = p
        sessions[peerId]?.track?.setVolume(p / 100f)
        publish()
    }

    /** Stop [peerId]'s sound here; that device stops sending and gets its own sound back. */
    @Synchronized
    fun stop(peerId: PeerId) {
        sessions.remove(peerId)?.end()
        publish()
    }

    @Synchronized
    fun stopAll() {
        sessions.values.toList().forEach { it.end() }
        sessions.clear()
        publish()
    }

    /** A call started or ended and *Music on calls* says pause: hold every source until it ends. */
    @Synchronized
    fun pauseForCall(paused: Boolean) {
        if (paused == _pausedForCall.value) return
        _pausedForCall.value = paused
        if (paused) sessions.values.forEach { it.hold() } // playback restarts once enough is buffered again
    }

    private fun publish() {
        _sources.value = sessions.values.map { Source(it.from, nameOf(it.from) ?: "A linked device", levels[it.from] ?: 100) }
    }

    /** The headphones, earbuds, hearing aids or car this phone plays into, if any. */
    private fun privateOutput(): String? = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { it.type in PRIVATE_OUTPUTS }
        ?.let { it.productName?.toString()?.takeIf(String::isNotBlank) ?: "your headphones" }

    private inner class Session(val from: PeerId, val track: AudioTrack, private val bytesPerMs: Int, private val frameSize: Int) : SoundSession {
        @Volatile override var ended = false
        private var buffered = 0
        private var started = false
        private val closed = AtomicBoolean(false)

        override fun write(pcm: ByteArray) {
            if (ended || closed.get() || pcm.isEmpty() || _pausedForCall.value) return
            val usable = pcm.size - pcm.size % frameSize
            // Non-blocking: what doesn't fit the buffer is dropped rather than letting the delay grow.
            // Stop can release the track between the check and the write: that ends this session too.
            val written = runCatching { track.write(pcm, 0, usable, AudioTrack.WRITE_NON_BLOCKING) }.getOrDefault(-1)
            if (written < 0) {
                end()
                return
            }
            if (!started) {
                buffered += written
                if (buffered >= bytesPerMs * START_MS) {
                    runCatching { track.play() }
                    started = true
                }
            }
        }

        fun hold() {
            if (started) runCatching { track.pause(); track.flush() }
            started = false
            buffered = 0
        }

        /** Ended here (Stop, the headphones left, or replaced): the sender sees the connection close. */
        fun end() {
            ended = true
            close()
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { track.pause(); track.flush(); track.release() }
            synchronized(this@HubMixer) {
                if (sessions[from] === this) {
                    sessions.remove(from)
                    publish()
                }
            }
        }
    }

    private companion object {
        const val START_MS = 120
        const val MAX_MS = 400
        val PRIVATE_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}
