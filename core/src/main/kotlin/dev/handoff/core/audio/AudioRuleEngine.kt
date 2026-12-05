package dev.handoff.core.audio

/** Something that happened to this device's sound. */
sealed interface AudioEvent {
    data object CallStarted : AudioEvent
    data object CallEnded : AudioEvent
    data class DeviceConnected(val address: String, val name: String) : AudioEvent
    data class DeviceDisconnected(val address: String) : AudioEvent

    /** The media volume changed, by the person or another app. */
    data class MediaVolumeChanged(val percent: Int) : AudioEvent
    data class CallVolumeChanged(val percent: Int) : AudioEvent

    /** The rules were edited, or the hub just started: apply limits to how things are now. */
    data object RulesChanged : AudioEvent

    /** On a call, the person asked for the music to be quieter (from the notification or the quick sheet). */
    data object CallMusicQuieter : AudioEvent

    /** On a call, the person asked to pause the music until the call ends. */
    data object CallMusicPause : AudioEvent

    /** On a call, the person asked for the music as it was before the call. */
    data object CallMusicRestore : AudioEvent
}

/** What Handoff has changed for the call in progress, to show and undo. */
data class CallAdjustment(val before: Int?, val paused: Boolean) {
    val changed: Boolean get() = before != null || paused
}

/** How things are when an event arrives. */
data class AudioSnapshot(
    val mediaPercent: Int,
    val callPercent: Int,
    val musicPlaying: Boolean,
    val inCall: Boolean,
    /** Addresses (upper case) of Bluetooth audio devices connected now. */
    val connected: Set<String>,
)

/** What the device should do. */
sealed interface AudioCommand {
    data class SetMedia(val percent: Int, val fade: Boolean) : AudioCommand
    data class SetCall(val percent: Int) : AudioCommand
    data object Pause : AudioCommand
    data object Play : AudioCommand

    /** Bring these headphones (Handoff's id) here. */
    data class MoveHere(val headphones: String) : AudioCommand
}

/**
 * Decides what to do for each [AudioEvent] under the current [AudioRules]. Pure: it keeps only
 * what it needs to undo its own changes (the volume before a call, whether it paused the music),
 * so it can be tested without a device.
 */
class AudioRuleEngine {
    /** Media volume before a call turned it down, to put back afterwards. */
    private var beforeCall: Int? = null

    /** Handoff paused the music for a call, so it plays it again afterwards. */
    private var pausedForCall = false

    /** What Handoff has changed for the call in progress; nothing when no call is going on. */
    val adjustment: CallAdjustment get() = CallAdjustment(beforeCall, pausedForCall)

    fun on(event: AudioEvent, now: AudioSnapshot, rules: AudioRules): List<AudioCommand> {
        val out = mutableListOf<AudioCommand>()
        val limit = mediaLimit(rules, now.connected)
        when (event) {
            AudioEvent.CallStarted -> {
                when (rules.duringCalls) {
                    CallMusic.TURN_DOWN -> if (beforeCall == null) {
                        beforeCall = now.mediaPercent
                        val down = now.mediaPercent * rules.callMusicLevel.coerceIn(0, 100) / 100
                        if (down < now.mediaPercent) out += AudioCommand.SetMedia(down, rules.smoothChanges)
                    }
                    CallMusic.PAUSE -> if (now.musicPlaying && !pausedForCall) {
                        pausedForCall = true
                        out += AudioCommand.Pause
                    }
                    CallMusic.LEAVE -> Unit
                }
                rules.callLimit?.let { if (now.callPercent > it) out += AudioCommand.SetCall(it) }
            }
            AudioEvent.CallEnded -> {
                beforeCall?.let { before ->
                    // Back to how it was, unless the person turned it up during the call.
                    val target = minOf(before, limit ?: 100)
                    if (target > now.mediaPercent) out += AudioCommand.SetMedia(target, rules.smoothChanges)
                }
                beforeCall = null
                if (pausedForCall) out += AudioCommand.Play
                pausedForCall = false
            }
            is AudioEvent.DeviceConnected -> {
                val r = rules.forDevice(event.address)
                val wanted = r?.connectVolume
                val target = wanted?.let { minOf(it, limit ?: 100) }
                when {
                    target != null && target != now.mediaPercent -> out += AudioCommand.SetMedia(target, rules.smoothChanges)
                    limit != null && now.mediaPercent > limit -> out += AudioCommand.SetMedia(limit, rules.smoothChanges)
                }
                if (r?.startPlaying == true && !now.musicPlaying && !now.inCall) out += AudioCommand.Play
            }
            is AudioEvent.DeviceDisconnected -> {
                val r = rules.forDevice(event.address)
                when (r?.onDisconnect) {
                    DisconnectAction.PAUSE -> if (now.musicPlaying) out += AudioCommand.Pause
                    DisconnectAction.MOVE_TO -> r.moveTo?.let { out += AudioCommand.MoveHere(it) }
                    else -> Unit
                }
            }
            is AudioEvent.MediaVolumeChanged -> {
                // A call's own turn-down is allowed to go below; only the ceiling is enforced.
                if (limit != null && event.percent > limit) out += AudioCommand.SetMedia(limit, fade = false)
            }
            is AudioEvent.CallVolumeChanged -> {
                rules.callLimit?.let { if (event.percent > it) out += AudioCommand.SetCall(it) }
            }
            AudioEvent.CallMusicQuieter -> if (now.inCall) {
                if (beforeCall == null) beforeCall = now.mediaPercent
                // Half as loud each time, then silent: a few taps reach any level.
                val down = if (now.mediaPercent <= QUIET_FLOOR) 0 else now.mediaPercent / 2
                if (down < now.mediaPercent) out += AudioCommand.SetMedia(down, fade = false)
            }
            AudioEvent.CallMusicPause -> if (now.inCall && now.musicPlaying && !pausedForCall) {
                pausedForCall = true
                out += AudioCommand.Pause
            }
            AudioEvent.CallMusicRestore -> if (now.inCall) {
                beforeCall?.let { before ->
                    val target = minOf(before, limit ?: 100)
                    if (target != now.mediaPercent) out += AudioCommand.SetMedia(target, rules.smoothChanges)
                }
                beforeCall = null
                if (pausedForCall) out += AudioCommand.Play
                pausedForCall = false
            }
            AudioEvent.RulesChanged -> {
                if (limit != null && now.mediaPercent > limit) out += AudioCommand.SetMedia(limit, rules.smoothChanges)
                rules.callLimit?.let { if (now.inCall && now.callPercent > it) out += AudioCommand.SetCall(it) }
            }
        }
        return out
    }

    companion object {
        /** At or below this, "Quieter" mutes the music instead of halving it (a phone's lowest step is often 7%). */
        const val QUIET_FLOOR = 10

        /** The lowest of the general limit and the limits of every device connected now. */
        fun mediaLimit(rules: AudioRules, connected: Set<String>): Int? =
            (listOfNotNull(rules.mediaLimit) + connected.mapNotNull { rules.forDevice(it)?.limit }).minOrNull()
    }
}
