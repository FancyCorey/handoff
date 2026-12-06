package dev.handoff.core.handoff

import dev.handoff.core.fakes.HEADSET_ID
import dev.handoff.core.fakes.TestHost
import dev.handoff.core.mesh.protocol.Ack
import dev.handoff.core.mesh.protocol.CallLoan
import dev.handoff.core.mesh.protocol.ErrorCode
import dev.handoff.core.mesh.protocol.ErrorReply
import dev.handoff.core.mesh.protocol.StatusRequest
import dev.handoff.core.mesh.protocol.StatusResponse
import dev.handoff.core.model.AudioConnectionState
import dev.handoff.core.model.AudioDeviceKind
import dev.handoff.core.model.BluetoothDeviceId
import dev.handoff.core.model.LogicalAudioDevice
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.model.PeerId
import dev.handoff.core.model.TrustedPeer
import dev.handoff.core.overview.CallLoans
import dev.handoff.core.overview.DeviceOverview
import dev.handoff.core.overview.Hub
import dev.handoff.core.overview.PeerOverview
import dev.handoff.core.ownership.Ownership
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone as the hub: what it announces, lending its headphones, and which devices play through it. */
class HubTest {
    private fun handler(host: TestHost, hub: Boolean, loans: MutableList<Pair<PeerId, CallLoan>>? = null) = HandoffRequestHandler(
        host.identity, host.devices, host.bluetooth, host.releaseHandler, host.ownership, host.events, "test", host.clock,
        hub = { hub },
        callLoan = loans?.let { list -> { from, _, loan -> list += from to loan } },
    )

    @Test
    fun `status says whether this device is the hub`() = runTest {
        val phone = TestHost("phone", this)
        val asked = StatusRequest("c1", phone.clock(), "peer-tab")
        val yes = handler(phone, hub = true).handle(PeerId("peer-tab"), asked) as StatusResponse
        val no = handler(phone, hub = false).handle(PeerId("peer-tab"), asked) as StatusResponse
        assertEquals(true, yes.hub)
        assertEquals(false, no.hub)
    }

    @Test
    fun `a call loan reaches the hub and is acknowledged`() = runTest {
        val phone = TestHost("phone", this)
        phone.mapHeadset(listOf(phone))
        val loans = mutableListOf<Pair<PeerId, CallLoan>>()
        val reply = handler(phone, hub = true, loans).handle(PeerId("peer-tab"), CallLoan("c2", phone.clock(), "peer-tab", HEADSET_ID.value, active = true))
        assertTrue(reply is Ack)
        assertEquals(PeerId("peer-tab"), loans.single().first)
        assertTrue(loans.single().second.active)
    }

    @Test
    fun `a device that lends nothing, or an unknown headset, is refused`() = runTest {
        val pc = TestHost("pc", this)
        pc.mapHeadset(listOf(pc))
        val loan = CallLoan("c3", pc.clock(), "peer-tab", HEADSET_ID.value, active = true)
        assertEquals(ErrorCode.UNSUPPORTED_TYPE, (handler(pc, hub = false).handle(PeerId("peer-tab"), loan) as ErrorReply).code)
        val unknown = loan.copy(logicalDeviceId = "nope")
        assertEquals(ErrorCode.MALFORMED, (handler(pc, hub = true, mutableListOf()).handle(PeerId("peer-tab"), unknown) as ErrorReply).code)
    }

    @Test
    fun `the tablet borrows and gives back through the transport`() = runTest {
        val (hosts, _) = TestHost.mesh(this, "phone", "tab")
        val (phone, tab) = hosts
        val loans = mutableListOf<Pair<PeerId, CallLoan>>()
        tab.transport.route(phone.id, handler(phone, hub = true, loans))
        val client = CallLoans(tab.id, tab.transport, tab.clock)
        assertTrue(client.send(phone.id, HEADSET_ID, active = true))
        assertTrue(client.send(phone.id, HEADSET_ID, active = false, keep = true))
        assertEquals(listOf(true to false, false to true), loans.map { it.second.active to it.second.keep })
    }

    private val hubPeer = PeerId("phone")
    private fun peer(id: PeerId, hub: Boolean, online: Boolean = true) = PeerOverview(TrustedPeer(id, id.value, ByteArray(0), 0), online, null, "android-phone", hub = hub)
    private fun pair(id: String, ownership: Ownership, mapped: Boolean = true) = DeviceOverview(
        LogicalAudioDevice(LogicalDeviceId(id), id, AudioDeviceKind.HEADPHONES, null, BluetoothDeviceId("0A:DE:40:00:00:01").takeIf { mapped }),
        AudioConnectionState.DISCONNECTED, ownership, listOf("My Phone"), null,
    )

    @Test
    fun `headphones on a reachable hub are found`() {
        val held = Hub.held(listOf(pair("buds", Ownership.Peer(hubPeer))), listOf(peer(hubPeer, hub = true)))
        assertEquals("buds", held?.device?.device?.logicalId?.value)
        assertEquals(hubPeer, held?.hub?.peer?.peerId)
    }

    @Test
    fun `not a hub, offline, elsewhere or not set up here means no hub`() {
        assertNull(Hub.held(listOf(pair("buds", Ownership.Peer(hubPeer))), listOf(peer(hubPeer, hub = false))))
        assertNull(Hub.held(listOf(pair("buds", Ownership.Peer(hubPeer))), listOf(peer(hubPeer, hub = true, online = false))))
        assertNull(Hub.held(listOf(pair("buds", Ownership.Local)), listOf(peer(hubPeer, hub = true))))
        assertNull(Hub.held(listOf(pair("buds", Ownership.Peer(hubPeer), mapped = false)), listOf(peer(hubPeer, hub = true))))
    }

    @Test
    fun `a hub gets a play-through card only while it holds headphones set up here`() {
        val devices = listOf(pair("buds", Ownership.Peer(hubPeer)))
        assertEquals("buds", Hub.holdsMine(peer(hubPeer, hub = true), devices)?.device?.displayName)
        assertNull(Hub.holdsMine(peer(hubPeer, hub = false), devices))
        assertFalse(Hub.holdsMine(peer(hubPeer, hub = true), listOf(pair("buds", Ownership.None))) != null)
    }
}
