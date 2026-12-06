package dev.handoff.app.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.handoff.core.audio.AudioRules
import dev.handoff.core.handoff.AutoSwitchMode
import dev.handoff.core.model.BluetoothDeviceId
import dev.handoff.core.model.LogicalDeviceId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AppSettings(
    val onboardingComplete: Boolean = false,
    /** Run the foreground service so peers can reach this device in the background. Opt-in: it needs a persistent notification. */
    val backgroundEnabled: Boolean = false,
    val restoreOnBoot: Boolean = true,
    val preferredDevice: LogicalDeviceId? = null,
    val autoSwitchMode: AutoSwitchMode = AutoSwitchMode.OFF,
    /** Opt-in: look for a new release on GitHub once a day. */
    val autoUpdateCheck: Boolean = false,
    val lastUpdateCheckMs: Long = 0,
    /** Successful moves so far, counted up to the point where the stage stops explaining them. */
    val movesDone: Int = 0,
    /** Reach linked devices over Bluetooth when they aren't on the same network. On by default. */
    val nearbyEnabled: Boolean = true,
    /** Local Bluetooth bonds for which the user chose Prefer SBC. Never shared with peers. */
    val preferSbc: Set<BluetoothDeviceId> = emptySet(),
    /** The audio hub's rules for this device. Never shared with peers. */
    val audioRules: AudioRules = AudioRules(),
    /** Light, dark, or the same as the device. Android keeps the app's choice too (see [Appearance]). */
    val appearance: Appearance = Appearance.SYSTEM,
    /** Android 12+: take the colours from the device's wallpaper or theme instead of Handoff teal. */
    val phoneColours: Boolean = true,
    /** On a device that makes calls: keep the headphones here and let the others play through it (the hub). */
    val keepHeadphonesHere: Boolean = true,
    /** On any other device: a call in an app borrows the hub's headphones, and gives them back after. */
    val borrowForCalls: Boolean = true,
)

/** How Handoff looks. Applied with Android's own per-app night mode, so the splash screen and system bars follow it. */
enum class Appearance { SYSTEM, LIGHT, DARK }

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context, scope: CoroutineScope) {
    private val store = context.applicationContext.settingsStore

    val settings: StateFlow<AppSettings> = store.data.map(::toSettings).stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** Repairs a preferred-headset id that no longer exists (e.g. it converged with a peer's id before this fix). */
    suspend fun repairPreferred(existing: Set<LogicalDeviceId>) {
        val current = current().preferredDevice
        if (current != null && current !in existing) setPreferredDevice(existing.firstOrNull())
    }

    /** Reads the persisted values (use before acting on settings at process start). */
    suspend fun current(): AppSettings = toSettings(store.data.first())

    private fun toSettings(p: Preferences) = AppSettings(
        onboardingComplete = p[ONBOARDING] ?: false,
        backgroundEnabled = p[BACKGROUND] ?: false,
        restoreOnBoot = p[BOOT] ?: true,
        preferredDevice = p[PREFERRED]?.let(::LogicalDeviceId),
        autoUpdateCheck = p[AUTO_UPDATE] ?: false,
        lastUpdateCheckMs = p[LAST_UPDATE_CHECK] ?: 0,
        movesDone = p[MOVES_DONE] ?: 0,
        nearbyEnabled = p[NEARBY] ?: true,
        preferSbc = p[PREFER_SBC].orEmpty().mapTo(mutableSetOf(), ::BluetoothDeviceId),
        audioRules = AudioRules.decode(p[AUDIO_RULES]),
        phoneColours = p[PHONE_COLOURS] ?: true,
        keepHeadphonesHere = p[KEEP_HERE] ?: true,
        borrowForCalls = p[BORROW_FOR_CALLS] ?: true,
        appearance = p[APPEARANCE]?.let { runCatching { Appearance.valueOf(it) }.getOrNull() } ?: Appearance.SYSTEM,
        autoSwitchMode = p[AUTO_MODE]?.let { runCatching { AutoSwitchMode.valueOf(it) }.getOrNull() } ?: AutoSwitchMode.OFF,
    )

    suspend fun setOnboardingComplete(value: Boolean) = store.edit { it[ONBOARDING] = value }
    suspend fun setBackgroundEnabled(value: Boolean) = store.edit { it[BACKGROUND] = value }
    suspend fun setRestoreOnBoot(value: Boolean) = store.edit { it[BOOT] = value }
    suspend fun setAutoSwitchMode(value: AutoSwitchMode) = store.edit { it[AUTO_MODE] = value.name }
    suspend fun setAutoUpdateCheck(value: Boolean) = store.edit { it[AUTO_UPDATE] = value }
    suspend fun setLastUpdateCheck(atMs: Long) = store.edit { it[LAST_UPDATE_CHECK] = atMs }
    suspend fun setNearbyEnabled(value: Boolean) = store.edit { it[NEARBY] = value }
    suspend fun setAppearance(value: Appearance) = store.edit { it[APPEARANCE] = value.name }
    suspend fun setPhoneColours(value: Boolean) = store.edit { it[PHONE_COLOURS] = value }
    suspend fun setKeepHeadphonesHere(value: Boolean) = store.edit { it[KEEP_HERE] = value }
    suspend fun setBorrowForCalls(value: Boolean) = store.edit { it[BORROW_FOR_CALLS] = value }
    suspend fun setPreferSbc(device: BluetoothDeviceId, value: Boolean) = store.edit {
        val address = device.address.uppercase()
        val current = it[PREFER_SBC].orEmpty()
        it[PREFER_SBC] = if (value) current + address else current - address
    }
    /** Changes the audio rules in one step, so quick edits from two controls can't undo each other. */
    suspend fun updateAudioRules(change: (AudioRules) -> AudioRules) = store.edit {
        it[AUDIO_RULES] = change(AudioRules.decode(it[AUDIO_RULES])).encode()
    }
    suspend fun setMovesDone(value: Int) {
        store.edit { it[MOVES_DONE] = value }
    }
    suspend fun setPreferredDevice(value: LogicalDeviceId?) = store.edit {
        if (value == null) it.remove(PREFERRED) else it[PREFERRED] = value.value
    }

    private companion object {
        val ONBOARDING = booleanPreferencesKey("onboarding_complete")
        val BACKGROUND = booleanPreferencesKey("background_enabled")
        val BOOT = booleanPreferencesKey("restore_on_boot")
        val PREFERRED = stringPreferencesKey("preferred_device")
        val AUTO_MODE = stringPreferencesKey("auto_switch_mode")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update_check")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val MOVES_DONE = intPreferencesKey("moves_done")
        val NEARBY = booleanPreferencesKey("nearby_enabled")
        val PREFER_SBC = stringSetPreferencesKey("prefer_sbc_addresses")
        val AUDIO_RULES = stringPreferencesKey("audio_rules")
        val APPEARANCE = stringPreferencesKey("appearance")
        val PHONE_COLOURS = booleanPreferencesKey("phone_colours")
        val KEEP_HERE = booleanPreferencesKey("keep_headphones_here")
        val BORROW_FOR_CALLS = booleanPreferencesKey("borrow_for_calls")
    }
}
