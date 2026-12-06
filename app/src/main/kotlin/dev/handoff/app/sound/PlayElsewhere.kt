package dev.handoff.app.sound

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import dev.handoff.core.mesh.transport.SoundOpenResult
import dev.handoff.core.mesh.transport.SoundStreamClient
import dev.handoff.core.model.PeerId
import dev.handoff.core.store.TrustedPeerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays this phone's sound on a linked PC: what apps play (music, videos, games; never calls) is
 * captured, sent over the usual encrypted session, and the phone goes quiet until it stops.
 * docs/DESIGN.md, "Play this phone's sound on".
 */
class PlayElsewhere(
    context: Context,
    private val client: SoundStreamClient,
    private val trust: TrustedPeerRepository,
    private val scope: CoroutineScope,
    private val windows: (PeerId) -> Boolean = { true },
) {
    sealed interface State {
        data object Idle : State
        data class Starting(val peerId: PeerId, val name: String) : State
        data class Playing(val peerId: PeerId, val name: String) : State
        /** It didn't start: [reason] says why, in plain words. */
        data class Failed(val peerId: PeerId, val name: String, val reason: String) : State
    }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null
    /** Which start is current: a run that was replaced must not reset the state or end the service. */
    @Volatile private var run = 0

    fun nameOf(peerId: PeerId): String = trust.find(peerId)?.displayName ?: "your PC"

    /** Called by [SoundShareService] once Android allowed the capture. [onEnd] runs when it stops for any reason. */
    @SuppressLint("MissingPermission") // RECORD_AUDIO is asked for by PlayElsewhereActivity before this.
    fun start(projection: MediaProjection, peerId: PeerId, onEnd: () -> Unit) {
        stop()
        val mine = ++run
        val name = nameOf(peerId)
        _state.value = State.Starting(peerId, name)
        // The system's own "Stop sharing" ends it too.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stop()
        }, Handler(Looper.getMainLooper()))
        job = scope.launch(Dispatchers.IO) {
            var mutedFrom: Int? = null
            var record: AudioRecord? = null
            var failed: String? = null
            val opened = client.open(peerId, SAMPLE_RATE, CHANNELS)
            val outlet = (opened as? SoundOpenResult.Playing)?.outlet
            try {
                if (outlet == null) {
                    failed = when {
                        opened != SoundOpenResult.NotSupported -> "$name didn't answer."
                        // A PC takes sound since 0.9.0; a phone as the hub since 0.10.0, and only while it has headphones.
                        windows(peerId) -> "$name needs Handoff 0.9.0 or later."
                        else -> "$name needs Handoff 0.10.0 or later, with its headphones connected."
                    }
                    return@launch
                }
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build()
                val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
                record = AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(maxOf(min, FRAME_BYTES * 8))
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    failed = "Android didn't allow it."
                    return@launch
                }
                record.startRecording()
                // Captured before the phone's own volume, so the phone can go quiet while the PC plays.
                mutedFrom = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                _state.value = State.Playing(peerId, name)
                val buffer = ByteArray(FRAME_BYTES)
                while (isActive) {
                    val n = record.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    if (n > 0 && !outlet.send(buffer.copyOf(n))) break // the PC stopped it or went away
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value !is State.Playing) failed = "Android didn't allow it."
            } finally {
                runCatching { record?.stop() }
                runCatching { record?.release() }
                outlet?.close()
                runCatching { projection.stop() }
                // Back to the old level, unless someone set the volume while it played.
                mutedFrom?.let { if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) }
                if (run == mine) {
                    _state.value = failed?.let { State.Failed(peerId, name, it) } ?: State.Idle
                    onEnd()
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Forget a failure once it has been seen. */
    fun clearFailure() {
        if (_state.value is State.Failed) _state.value = State.Idle
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        /** 20 ms of 16-bit stereo. */
        const val FRAME_BYTES = SAMPLE_RATE / 50 * CHANNELS * 2
    }
}
