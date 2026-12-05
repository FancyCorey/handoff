package dev.handoff.app.service

import dev.handoff.app.runtime.HandoffActions
import dev.handoff.core.handoff.HandoffResult
import dev.handoff.core.handoff.TransferTrigger
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.store.LogicalDeviceRepository
import dev.handoff.core.text.HandoffTexts

/**
 * Moves started where the app isn't showing (the Quick Settings tile, a notification button).
 * The shade is the only place the person is looking, so the move shows there: a notification
 * with Cancel while it runs, nothing once it worked (the tile says "Connected here"), and the
 * reason with Try again when it failed.
 */
class OutsideMoves(
    private val actions: HandoffActions,
    private val devices: LogicalDeviceRepository,
    private val notifications: Notifications,
) {
    fun start(id: LogicalDeviceId, trigger: TransferTrigger) {
        val name = devices.find(id)?.displayName
        if (name != null) notifications.showMoving(id, name)
        actions.moveHere(id, trigger) { result ->
            when (result) {
                is HandoffResult.Failed, HandoffResult.MissingLocalMapping ->
                    if (name != null) notifications.showMoveFailed(id, name, HandoffTexts.result(result)) else notifications.cancelMove(id)
                else -> notifications.cancelMove(id)
            }
        }
    }
}
