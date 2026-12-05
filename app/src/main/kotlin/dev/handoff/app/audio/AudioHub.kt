package dev.handoff.app.audio

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import dev.handoff.app.persistence.SettingsRepository
import dev.handoff.app.service.Notifications
import dev.handoff.app.runtime.HandoffActions
import dev.handoff.app.runtime.HandoffRuntime
import dev.handoff.core.audio.AudioCommand
import dev.handoff.core.audio.AudioEvent
import dev.handoff.core.audio.AudioRuleEngine
import dev.handoff.core.audio.AudioRules
import dev.handoff.core.audio.AudioSnapshot
import dev.handoff.core.audio.CallAdjustment
import dev.handoff.core.audio.Volume
import dev.handoff.core.handoff.TransferTrigger
import dev.handoff.core.model.LogicalDeviceId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A paired Bluetooth device that plays sound, for the hub's "Each device" list. */
/** A call going on now, and what Handoff changed for it. [media] is the music level it is heading to. */
data class CallState(
    val inCall: Boolean = false,
    val adjustment: CallAdjustment = CallAdjustment(null, false),
    val media: Int = 0,
    /** Music is playing now (or Handoff just asked it to), so "Pause music" means something. */
    val musicPlaying: Boolean = false,
)

data class PairedAudio(val address: String, val name: String, val kind: Kind, val connected: Boolean) {
    enum class Kind { CAR, HEADPHONES, SPEAKER, OTHER }
}

/**
 * The audio hub: carries out [AudioRules] on this device. It listens for calls (Android's audio
 * mode, no permission needed), volume changes and Bluetooth audio devices connecting, asks
 * [AudioRuleEngine] what to do, and does it with [AudioManager].
 *
 * It runs while [HandoffRuntime] does: while Handoff is open, or all the time when the person
 * chose Stay reachable. Nothing here is sent to other devices.
 */
class AudioHub(
    context: Context,
    private val settings: SettingsRepository,
    private val actions: HandoffActions,
    runtime: HandoffRuntime,
    private val scope: CoroutineScope,
    private val notifications: Notifications,
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val engine = AudioRuleEngine()
    private val events = Channel<AudioEvent>(Channel.UNLIMITED)

    private var active = false
    private var inCall = false
    private var lastMedia = -1
    private var lastCall = -1
    private var fade: Job? = null

    /** Bluetooth audio devices connected now, by address, with the profiles that are up. */
    private val connected = mutableMapOf<String, MutableSet<Int>>()

    private val _media = MutableStateFlow(mediaPercent())

    /** The media volume now, as a percentage, while the hub is running. */
    val media: StateFlow<Int> = _media.asStateFlow()

    private val _call = MutableStateFlow(CallState())

    /** Whether a call is going on and what Handoff changed for it, for the quick sheet. */
    val call: StateFlow<CallState> = _call.asStateFlow()

    /** Whether the hub is running (it only acts while Handoff is). */
    val running: Boolean get() = active

    init {
        // Events, volume changes and the connected list are all handled on the main thread.
        scope.launch(Dispatchers.Main) { for (e in events) handle(e) }
        scope.launch { runtime.running.collect { if (it) start() else stop() } }
        scope.launch {
            settings.settings.map { it.audioRules }.distinctUntilChanged().drop(1).collect { if (active) events.trySend(AudioEvent.RulesChanged) }
        }
    }

    /** The person moved the volume slider in the hub; the limit still applies. */
    fun setMedia(percent: Int) {
        val limit = AudioRuleEngine.mediaLimit(settings.settings.value.audioRules, connected.keys)
        apply(AudioCommand.SetMedia(minOf(percent, limit ?: 100), fade = false))
    }

    /**
     * The person's choice for the music on this call: [AudioEvent.CallMusicQuieter],
     * [AudioEvent.CallMusicPause] or [AudioEvent.CallMusicRestore]. Ignored when no call is going on.
     */
    fun onCallChoice(event: AudioEvent) {
        events.trySend(event)
    }

    /** Paired devices that play sound (cars, headphones, speakers), connected ones first. */
    fun pairedAudioDevices(): List<PairedAudio> {
        if (!canUseBluetooth()) return emptyList()
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty()
                .mapNotNull { d ->
                    val cls = d.bluetoothClass ?: return@mapNotNull null
                    if (cls.majorDeviceClass != BluetoothClass.Device.Major.AUDIO_VIDEO) return@mapNotNull null
                    val kind = when (cls.deviceClass) {
                        BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> PairedAudio.Kind.CAR
                        BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
                        BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> PairedAudio.Kind.HEADPHONES
                        BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
                        BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> PairedAudio.Kind.SPEAKER
                        else -> PairedAudio.Kind.OTHER
                    }
                    val address = d.address.uppercase()
                    PairedAudio(address, d.alias ?: d.name ?: address, kind, address in connected)
                }
                .sortedWith(compareByDescending<PairedAudio> { it.connected }.thenBy { it.name.lowercase() })
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    // ---- listening ---------------------------------------------------------------------

    private val modeListener = AudioManager.OnModeChangedListener { mode ->
        val call = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
        if (call != inCall) {
            inCall = call
            events.trySend(if (call) AudioEvent.CallStarted else AudioEvent.CallEnded)
        }
    }

    private val volumeObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val m = mediaPercent()
            val c = callPercent()
            _media.value = m
            if (m != lastMedia) {
                lastMedia = m
                events.trySend(AudioEvent.MediaVolumeChanged(m))
            }
            if (c != lastCall) {
                lastCall = c
                if (inCall) events.trySend(AudioEvent.CallVolumeChanged(c))
            }
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val profile = when (intent.action) {
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> BluetoothProfile.A2DP
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> BluetoothProfile.HEADSET
                else -> return
            }
            val device = (
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                ) ?: return
            val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
            val address = device.address.uppercase()
            val name = try {
                device.alias ?: device.name ?: address
            } catch (e: SecurityException) {
                address
            }
            val profiles = connected.getOrPut(address) { mutableSetOf() }
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> if (profiles.add(profile) && profiles.size == 1) {
                    events.trySend(AudioEvent.DeviceConnected(address, name))
                }
                BluetoothProfile.STATE_DISCONNECTED -> if (profiles.remove(profile) && profiles.isEmpty()) {
                    connected.remove(address)
                    events.trySend(AudioEvent.DeviceDisconnected(address))
                }
            }
            if (profiles.isEmpty()) connected.remove(address)
        }
    }

    private fun start() = main.post {
        if (active) return@post
        active = true
        connected.clear()
        currentBluetoothOutputs().forEach { connected[it] = mutableSetOf(BluetoothProfile.A2DP) }
        inCall = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
        lastMedia = mediaPercent()
        lastCall = callPercent()
        _media.value = lastMedia
        audio.addOnModeChangedListener(ContextCompat.getMainExecutor(app), modeListener)
        app.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        if (canUseBluetooth()) {
            val filter = IntentFilter().apply {
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            }
            // Protected system broadcasts: registered exported, as in SystemBluetoothEvents.
            ContextCompat.registerReceiver(app, bluetoothReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }
        events.trySend(AudioEvent.RulesChanged)
    }

    private fun stop() = main.post {
        if (!active) return@post
        active = false
        audio.removeOnModeChangedListener(modeListener)
        app.contentResolver.unregisterContentObserver(volumeObserver)
        runCatching { app.unregisterReceiver(bluetoothReceiver) }
        fade?.cancel()
        _call.value = CallState()
        notifications.cancelCallMusic()
    }

    // ---- deciding and doing ------------------------------------------------------------

    private fun handle(event: AudioEvent) {
        if (!active) return
        val rules = settings.settings.value.audioRules
        val now = AudioSnapshot(mediaPercent(), callPercent(), audio.isMusicActive, inCall, connected.keys.toSet())
        val commands = engine.on(event, now, rules)
        commands.forEach { command ->
            Log.i(TAG, "$event -> $command")
            if (command == AudioCommand.Play && event is AudioEvent.DeviceConnected) playWhenRouted() else apply(command)
        }
        // The level the music is heading to, even while a fade is still under way.
        val media = commands.filterIsInstance<AudioCommand.SetMedia>().lastOrNull()?.percent ?: now.mediaPercent
        val adjustment = engine.adjustment
        val musicOn = now.musicPlaying && AudioCommand.Pause !in commands || AudioCommand.Play in commands
        _call.value = CallState(inCall, adjustment, media, musicOn)
        if (inCall && (adjustment.changed || musicOn)) {
            notifications.showCallMusic(media, adjustment.before, adjustment.paused, musicOn)
        } else {
            notifications.cancelCallMusic()
        }
    }

    private fun apply(command: AudioCommand) {
        when (command) {
            is AudioCommand.SetMedia -> setMediaVolume(command.percent, command.fade)
            is AudioCommand.SetCall -> setVolume(AudioManager.STREAM_VOICE_CALL, command.percent)
            AudioCommand.Pause -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            AudioCommand.Play -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            is AudioCommand.MoveHere -> actions.moveHere(LogicalDeviceId(command.headphones), TransferTrigger.AUTOMATIC)
        }
    }

    private fun setMediaVolume(percent: Int, smooth: Boolean) {
        fade?.cancel()
        val stream = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(stream)
        val target = step(percent, max)
        val from = audio.getStreamVolume(stream)
        if (!smooth || abs(target - from) <= 1) {
            setVolume(stream, percent)
            return
        }
        // About a second from start to end, one Android step at a time.
        fade = scope.launch(Dispatchers.Main) {
            val steps = abs(target - from)
            val dir = if (target > from) 1 else -1
            for (i in 1..steps) {
                runCatching { audio.setStreamVolume(stream, from + dir * i, 0) }
                delay(FADE_MS / steps)
            }
        }
    }

    private fun setVolume(stream: Int, percent: Int) {
        val max = audio.getStreamMaxVolume(stream)
        val min = audio.getStreamMinVolume(stream)
        val step = step(percent, max).coerceAtLeast(min)
        try {
            audio.setStreamVolume(stream, step, 0)
        } catch (e: SecurityException) {
            // Do Not Disturb can refuse volume changes; the rule simply doesn't apply then.
            Log.w(TAG, "volume change refused: ${e.message}")
        }
        if (stream == AudioManager.STREAM_MUSIC) _media.value = Volume.toPercent(step, max)
    }

    /**
     * The Android step for [percent]: never above it (a limit must hold), but never silent when the
     * rule asked for some sound. Turning 33% down to a fifth is 6%, below the first of 15 steps.
     */
    private fun step(percent: Int, max: Int): Int {
        val s = Volume.toStepAtMost(percent, max)
        return if (s == 0 && percent > 0) 1 else s
    }

    /**
     * Play for a device that just connected. Android is still moving the sound to it for about a
     * second, and a play key sent meanwhile is dropped (seen with a car on the emulator). So wait,
     * press play, and press it once more if nothing started.
     */
    private fun playWhenRouted() {
        scope.launch(Dispatchers.Main) {
            repeat(PLAY_ATTEMPTS) {
                delay(ROUTE_SETTLE_MS)
                if (!active || inCall || audio.isMusicActive) return@launch
                mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            }
        }
    }

    private fun mediaKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    private fun mediaPercent() = streamPercent(AudioManager.STREAM_MUSIC)
    private fun callPercent() = streamPercent(AudioManager.STREAM_VOICE_CALL)
    private fun streamPercent(stream: Int) = Volume.toPercent(audio.getStreamVolume(stream), audio.getStreamMaxVolume(stream))

    private fun currentBluetoothOutputs(): Set<String> = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .filter { it.type in BLUETOOTH_OUTPUTS && it.address.isNotBlank() }
        .mapTo(mutableSetOf()) { it.address.uppercase() }

    private fun canUseBluetooth() =
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val TAG = "AudioHub"
        const val FADE_MS = 1_000L
        const val ROUTE_SETTLE_MS = 1_500L
        const val PLAY_ATTEMPTS = 2
        val BLUETOOTH_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
    }
}
