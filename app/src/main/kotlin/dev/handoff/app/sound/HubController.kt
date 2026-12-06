package dev.handoff.app.sound

import android.content.Context
import dev.handoff.app.audio.AudioHub
import dev.handoff.app.persistence.SettingsRepository
import dev.handoff.app.service.Notifications
import dev.handoff.app.service.OutsideMoves
import dev.handoff.app.ui.ThisDevice
import dev.handoff.core.audio.CallMusic
import dev.handoff.core.handoff.TransferTrigger
import dev.handoff.core.mesh.protocol.CallLoan
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.model.PeerId
import dev.handoff.core.store.LogicalDeviceRepository
import dev.handoff.core.store.TrustedPeerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * This phone as the hub (docs/DESIGN.md, "The phone as the hub"): says so to the other devices,
 * shows what plays through it, holds that sound during a call when *Music on calls* says pause,
 * and lends the headphones for a call in an app on another device.
 */
class HubController(
    private val context: Context,
    private val mixer: HubMixer,
    private val audioHub: AudioHub,
    private val settings: SettingsRepository,
    private val notifications: Notifications,
    private val moves: OutsideMoves,
    private val devices: LogicalDeviceRepository,
    private val trust: TrustedPeerRepository,
    scope: CoroutineScope,
) {
    /** Announced to the other devices: this device makes calls and keeps the headphones. */
    fun isHub(): Boolean = ThisDevice.makesCalls(context) && settings.settings.value.keepHeadphonesHere

    init {
        scope.launch {
            combine(mixer.sources, mixer.output) { sources, output -> sources to output }.collect { (sources, output) ->
                notifications.showHubPlaying(sources.map { it.name }, output)
            }
        }
        scope.launch {
            combine(audioHub.call, settings.settings) { call, s -> call.inCall && s.audioRules.duringCalls == CallMusic.PAUSE }
                .distinctUntilChanged()
                .collect(mixer::pauseForCall)
        }
    }

    /** A device asked for the headphones for a call in an app, or gave them back. */
    fun onCallLoan(from: PeerId, id: LogicalDeviceId, loan: CallLoan) {
        val name = devices.find(id)?.displayName ?: "Your headphones"
        val borrower = trust.find(from)?.displayName ?: "another device"
        when {
            loan.active -> notifications.showLentForCall(id, name, borrower)
            loan.keep -> notifications.cancelLent(id)
            else -> {
                notifications.cancelLent(id)
                moves.start(id, TransferTrigger.AUTOMATIC)
            }
        }
    }

    /** Bring them back now, from the notification. */
    fun bringBack(id: LogicalDeviceId) {
        notifications.cancelLent(id)
        moves.start(id, TransferTrigger.NOTIFICATION)
    }
}
