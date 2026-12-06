package dev.handoff.core.overview

import dev.handoff.core.mesh.protocol.Ack
import dev.handoff.core.mesh.protocol.CallLoan
import dev.handoff.core.mesh.protocol.PeerMessage
import dev.handoff.core.mesh.transport.CommandResult
import dev.handoff.core.mesh.transport.PeerTransport
import dev.handoff.core.model.PeerId
import dev.handoff.core.ownership.Ownership

/**
 * The phone as the hub: one device keeps the headphones (the one that makes the calls) and the
 * others play through it. docs/DESIGN.md, "The phone as the hub".
 */
object Hub {
    /** Headphones set up here that a reachable hub holds now, with that hub; null when there are none. */
    data class Held(val device: DeviceOverview, val hub: PeerOverview)

    fun held(devices: List<DeviceOverview>, peers: List<PeerOverview>): Held? {
        val hubs = peers.filter { it.hub && it.online }.associateBy { it.peer.peerId }
        return devices.asSequence()
            .filter { it.device.localDeviceId != null && !it.connectedHere && !it.transferRunning }
            .mapNotNull { d -> (d.ownership as? Ownership.Peer)?.let { hubs[it.peerId] }?.let { Held(d, it) } }
            .firstOrNull()
    }

    /** Whether [peer] is a hub that holds headphones set up here: it gets a *Play there* card. */
    fun holdsMine(peer: PeerOverview, devices: List<DeviceOverview>): DeviceOverview? =
        if (!peer.hub) null else devices.firstOrNull { it.device.localDeviceId != null && (it.ownership as? Ownership.Peer)?.peerId == peer.peer.peerId }
}

/** Tells the hub this device borrows its headphones for a call, gives them back, or keeps them. */
class CallLoans(
    private val selfId: PeerId,
    private val transport: PeerTransport,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** True when the hub acknowledged it (Handoff 0.9.2+). */
    suspend fun send(hub: PeerId, device: dev.handoff.core.model.LogicalDeviceId, active: Boolean, keep: Boolean = false): Boolean {
        val message = CallLoan(PeerMessage.newCommandId(), clock(), selfId.value, device.value, active, keep)
        return (transport.request(hub, message, TIMEOUT_MS) as? CommandResult.Reply)?.message is Ack
    }

    private companion object {
        const val TIMEOUT_MS = 4_000L
    }
}
