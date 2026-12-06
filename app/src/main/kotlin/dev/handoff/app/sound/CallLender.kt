package dev.handoff.app.sound

import android.content.Context
import android.media.AudioManager
import dev.handoff.app.persistence.SettingsRepository
import dev.handoff.app.service.Notifications
import dev.handoff.app.service.OutsideMoves
import dev.handoff.core.handoff.TransferTrigger
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.model.PeerId
import dev.handoff.core.overview.CallLoans
import dev.handoff.core.overview.Hub
import dev.handoff.core.overview.OverviewRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A call in an app here (WhatsApp and the like) while the hub holds the headphones: the hub can't
 * carry it (Android doesn't let apps capture call audio, and the microphone is on the hub), so
 * the headphones come here for the call and go back when it ends. docs/DESIGN.md, "The phone as
 * the hub". Phone calls are never borrowed: they ring on the hub, which has the headphones.
 */
class CallLender(
    context: Context,
    private val settings: SettingsRepository,
    private val overview: OverviewRepository,
    private val loans: CallLoans,
    private val moves: OutsideMoves,
    private val play: PlayElsewhere,
    private val notifications: Notifications,
    private val isHub: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private data class Loan(val device: LogicalDeviceId, val hub: PeerId, val name: String, val hubName: String)

    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    @Volatile private var loan: Loan? = null
    @Volatile private var borrowing = false

    init {
        audio.addOnModeChangedListener(app.mainExecutor) { mode -> onMode(mode) }
    }

    private fun onMode(mode: Int) {
        when (mode) {
            AudioManager.MODE_IN_COMMUNICATION -> if (loan == null && !borrowing) borrow()
            AudioManager.MODE_NORMAL -> loan?.let { giveBack(it) }
        }
    }

    private fun borrow() {
        if (!settings.settings.value.borrowForCalls || isHub()) return
        borrowing = true
        scope.launch {
            try {
                // first(): the overview only runs while someone watches it.
                val held = Hub.held(overview.devices.first(), overview.peers.first()) ?: return@launch
                if (audio.mode != AudioManager.MODE_IN_COMMUNICATION) return@launch // the call already ended
                val l = Loan(held.device.device.logicalId, held.hub.peer.peerId, held.device.device.displayName, held.hub.peer.displayName)
                loan = l
                // This device's sound mustn't keep playing on the hub, now without its headphones.
                if ((play.state.value as? PlayElsewhere.State.Playing)?.peerId == l.hub) app.startService(SoundShareService.stopIntent(app))
                notifications.showBorrowedForCall(l.device, l.name, l.hubName)
                loans.send(l.hub, l.device, active = true)
                moves.start(l.device, TransferTrigger.AUTOMATIC)
            } finally {
                borrowing = false
            }
        }
    }

    private fun giveBack(l: Loan) {
        loan = null
        notifications.cancelBorrowed(l.device)
        scope.launch { loans.send(l.hub, l.device, active = false) } // the hub takes them back
    }

    /** Keep them here, from the notification: the call ending doesn't send them back. */
    fun keep() {
        val l = loan ?: return
        loan = null
        notifications.cancelBorrowed(l.device)
        scope.launch { loans.send(l.hub, l.device, active = false, keep = true) }
    }
}
