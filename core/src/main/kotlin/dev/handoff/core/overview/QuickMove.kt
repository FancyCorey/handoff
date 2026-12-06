package dev.handoff.core.overview

import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.ownership.Ownership

/** The one pair a single tap outside the app moves here (Android's Staying reachable notification). */
object QuickMove {
    /**
     * The Quick Settings tile's pair ([preferred]), or with none chosen the only pair set up here;
     * only while another device has it and no move is running, so the button never guesses.
     */
    fun pair(devices: List<DeviceOverview>, preferred: LogicalDeviceId?): DeviceOverview? {
        val mapped = devices.filter { it.device.localDeviceId != null }
        val pair = if (preferred != null) mapped.firstOrNull { it.device.logicalId == preferred } else mapped.singleOrNull()
        return pair?.takeIf { it.ownership is Ownership.Peer && !it.connectedHere && !it.transferRunning && it.holders.isNotEmpty() }
    }
}
