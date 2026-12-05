package dev.handoff.core.audio

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * The audio hub's settings: what this device does with its own sound. They stay on this device
 * (each device keeps its own) and are never sent to peers. Volumes are percentages of the
 * device's own range, because Android moves volume in its own steps.
 */
@Serializable
data class AudioRules(
    /** Media never goes above this percentage. Null: no limit. */
    val mediaLimit: Int? = null,
    /** Volume changes Handoff makes fade over about a second instead of jumping. */
    val smoothChanges: Boolean = true,
    val duringCalls: CallMusic = CallMusic.LEAVE,
    /** With [CallMusic.TURN_DOWN]: the music's level during a call, as a percentage of what it was. */
    val callMusicLevel: Int = 20,
    /** Calls never go above this percentage. Null: no limit. */
    val callLimit: Int? = null,
    /** Rules for single Bluetooth devices, by address (upper case). */
    val devices: Map<String, DeviceRules> = emptyMap(),
) {
    fun forDevice(address: String): DeviceRules? = devices[address.uppercase()]

    fun withDevice(address: String, rules: DeviceRules?): AudioRules {
        val key = address.uppercase()
        return copy(devices = if (rules == null || rules.isEmpty()) devices - key else devices + (key to rules))
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        /** Reads saved rules; anything unreadable falls back to no rules rather than failing. */
        fun decode(text: String?): AudioRules =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: AudioRules()
    }
}

/** What music does while a call is on. */
@Serializable
enum class CallMusic { TURN_DOWN, PAUSE, LEAVE }

/** What happens when one Bluetooth device connects and disconnects. */
@Serializable
data class DeviceRules(
    /** Shown in the list even when the device isn't nearby. */
    val name: String,
    /** Set media to this percentage when it connects. Null: leave the volume alone. */
    val connectVolume: Int? = null,
    /** Start playing what was last playing when it connects. */
    val startPlaying: Boolean = false,
    /** While it's connected, media never goes above this percentage. */
    val limit: Int? = null,
    val onDisconnect: DisconnectAction = DisconnectAction.NOTHING,
    /** With [DisconnectAction.MOVE_TO]: the headphones (Handoff's id) to bring here. */
    val moveTo: String? = null,
) {
    fun isEmpty() = connectVolume == null && !startPlaying && limit == null && onDisconnect == DisconnectAction.NOTHING
}

@Serializable
enum class DisconnectAction { NOTHING, PAUSE, MOVE_TO }

object Volume {
    /**
     * Roughly how far below full volume [percent] is, in dB. Android's steps don't map exactly to
     * decibels, so the screens always say "about".
     */
    fun approxDb(percent: Int): Int? = if (percent <= 0) null else (40 * log10(percent / 100.0)).roundToInt()

    /** "about −14 dB", "full volume" or "muted". */
    fun dbLabel(percent: Int): String = when (val db = approxDb(percent)) {
        null -> "muted"
        0 -> "full volume"
        else -> "about −${-db} dB"
    }

    /** The nearest of the device's [steps] (0..max) to [percent], and back. */
    fun toStep(percent: Int, max: Int): Int = (percent.coerceIn(0, 100) * max / 100.0).roundToInt().coerceIn(0, max)
    fun toPercent(step: Int, max: Int): Int = if (max <= 0) 0 else (step * 100.0 / max).roundToInt()

    /**
     * The nearest step that doesn't read as more than [percent]. Limits fall between steps (50% of
     * 15 steps is 7.5), and rounding up would land just over the limit and trip it again.
     */
    fun toStepAtMost(percent: Int, max: Int): Int {
        val step = toStep(percent, max)
        return if (step > 0 && toPercent(step, max) > percent) step - 1 else step
    }
}
