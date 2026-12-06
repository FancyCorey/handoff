package dev.handoff.core.overview

import dev.handoff.core.model.AudioConnectionState
import dev.handoff.core.model.AudioDeviceKind
import dev.handoff.core.model.BluetoothDeviceId
import dev.handoff.core.model.LogicalAudioDevice
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.model.PeerId
import dev.handoff.core.ownership.Ownership
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickMoveTest {
    private val elsewhere = Ownership.Peer(PeerId("pc"))

    private fun pair(
        id: String,
        ownership: Ownership = elsewhere,
        state: AudioConnectionState = AudioConnectionState.DISCONNECTED,
        mapped: Boolean = true,
    ) = DeviceOverview(
        device = LogicalAudioDevice(
            LogicalDeviceId(id), id, AudioDeviceKind.HEADPHONES, null,
            BluetoothDeviceId("0A:DE:40:00:00:01").takeIf { mapped },
        ),
        localState = state,
        ownership = ownership,
        holders = if (ownership is Ownership.Peer) listOf("Studio PC") else emptyList(),
        transfer = null,
    )

    @Test
    fun `the only pair, on another device, is offered`() {
        assertEquals("buds", QuickMove.pair(listOf(pair("buds")), null)?.device?.logicalId?.value)
    }

    @Test
    fun `the tile's pair wins over the others`() {
        val devices = listOf(pair("buds"), pair("cans"))
        assertEquals("cans", QuickMove.pair(devices, LogicalDeviceId("cans"))?.device?.logicalId?.value)
    }

    @Test
    fun `with several pairs and none chosen it doesn't guess`() {
        assertNull(QuickMove.pair(listOf(pair("buds"), pair("cans")), null))
    }

    @Test
    fun `nothing while the pair is here, nowhere known, or not set up here`() {
        assertNull(QuickMove.pair(listOf(pair("buds", Ownership.Local, AudioConnectionState.CONNECTED)), null))
        assertNull(QuickMove.pair(listOf(pair("buds", Ownership.Unknown(null))), null))
        assertNull(QuickMove.pair(listOf(pair("buds", mapped = false)), null))
    }

    @Test
    fun `a chosen pair that isn't elsewhere hides the button even if another pair is`() {
        val devices = listOf(pair("buds", Ownership.None), pair("cans"))
        assertNull(QuickMove.pair(devices, LogicalDeviceId("buds")))
    }
}
