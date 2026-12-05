package dev.handoff.core.audio

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class AudioRuleEngineTest {
    private val car = "AA:BB:CC:00:00:01"
    private val buds = "AA:BB:CC:00:00:02"

    private fun now(media: Int = 50, call: Int = 50, playing: Boolean = true, inCall: Boolean = false, connected: Set<String> = emptySet()) =
        AudioSnapshot(media, call, playing, inCall, connected)

    @Test
    fun `turn down during a call and put it back after`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.TURN_DOWN, callMusicLevel = 20)
        assertEquals(listOf(AudioCommand.SetMedia(12, fade = true)), e.on(AudioEvent.CallStarted, now(media = 60), rules))
        assertEquals(listOf(AudioCommand.SetMedia(60, fade = true)), e.on(AudioEvent.CallEnded, now(media = 12), rules))
    }

    @Test
    fun `after a call the volume never goes back above the limit`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.TURN_DOWN, mediaLimit = 40)
        e.on(AudioEvent.CallStarted, now(media = 60), rules)
        assertEquals(listOf(AudioCommand.SetMedia(40, fade = true)), e.on(AudioEvent.CallEnded, now(media = 12), rules))
    }

    @Test
    fun `turned up during the call stays where the person put it`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.TURN_DOWN)
        e.on(AudioEvent.CallStarted, now(media = 50), rules)
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.CallEnded, now(media = 70), rules))
    }

    @Test
    fun `pause for a call only when music was playing, and play after`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.PAUSE)
        assertEquals(listOf(AudioCommand.Pause), e.on(AudioEvent.CallStarted, now(playing = true), rules))
        assertEquals(listOf(AudioCommand.Play), e.on(AudioEvent.CallEnded, now(playing = false), rules))

        val idle = AudioRuleEngine()
        assertEquals(emptyList<AudioCommand>(), idle.on(AudioEvent.CallStarted, now(playing = false), rules))
        assertEquals(emptyList<AudioCommand>(), idle.on(AudioEvent.CallEnded, now(playing = false), rules))
    }

    @Test
    fun `call volume is capped at the start of a call and when changed`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(callLimit = 70)
        assertEquals(listOf(AudioCommand.SetCall(70)), e.on(AudioEvent.CallStarted, now(call = 90), rules))
        assertEquals(listOf(AudioCommand.SetCall(70)), e.on(AudioEvent.CallVolumeChanged(85), now(inCall = true), rules))
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.CallVolumeChanged(60), now(inCall = true), rules))
    }

    @Test
    fun `media limit pulls the volume back down at once`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(mediaLimit = 80)
        assertEquals(listOf(AudioCommand.SetMedia(80, fade = false)), e.on(AudioEvent.MediaVolumeChanged(93), now(), rules))
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.MediaVolumeChanged(80), now(), rules))
    }

    @Test
    fun `a device's own limit applies only while it is connected, and the lowest wins`() {
        val rules = AudioRules(mediaLimit = 80).withDevice(buds, DeviceRules("Aurora Buds", limit = 60))
        assertEquals(80, AudioRuleEngine.mediaLimit(rules, emptySet()))
        assertEquals(60, AudioRuleEngine.mediaLimit(rules, setOf(buds)))
        val e = AudioRuleEngine()
        assertEquals(listOf(AudioCommand.SetMedia(60, fade = false)), e.on(AudioEvent.MediaVolumeChanged(70), now(connected = setOf(buds)), rules))
    }

    @Test
    fun `car sets its volume and starts playing when it connects`() {
        val rules = AudioRules().withDevice(car, DeviceRules("Car stereo", connectVolume = 60, startPlaying = true))
        val got = AudioRuleEngine().on(AudioEvent.DeviceConnected(car.lowercase(), "Car stereo"), now(media = 30, playing = false, connected = setOf(car)), rules)
        assertEquals(listOf(AudioCommand.SetMedia(60, fade = true), AudioCommand.Play), got)
    }

    @Test
    fun `connect volume never goes above a limit`() {
        val rules = AudioRules(mediaLimit = 50).withDevice(car, DeviceRules("Car stereo", connectVolume = 70))
        assertEquals(
            listOf(AudioCommand.SetMedia(50, fade = true)),
            AudioRuleEngine().on(AudioEvent.DeviceConnected(car, "Car stereo"), now(media = 30, connected = setOf(car)), rules),
        )
    }

    @Test
    fun `no music starts during a call`() {
        val rules = AudioRules().withDevice(car, DeviceRules("Car stereo", startPlaying = true))
        assertEquals(emptyList<AudioCommand>(), AudioRuleEngine().on(AudioEvent.DeviceConnected(car, "Car stereo"), now(playing = false, inCall = true), rules))
    }

    @Test
    fun `disconnect pauses or moves the headphones here`() {
        val pause = AudioRules().withDevice(car, DeviceRules("Car stereo", onDisconnect = DisconnectAction.PAUSE))
        assertEquals(listOf(AudioCommand.Pause), AudioRuleEngine().on(AudioEvent.DeviceDisconnected(car), now(playing = true), pause))
        assertEquals(emptyList<AudioCommand>(), AudioRuleEngine().on(AudioEvent.DeviceDisconnected(car), now(playing = false), pause))

        val move = AudioRules().withDevice(car, DeviceRules("Car stereo", onDisconnect = DisconnectAction.MOVE_TO, moveTo = "aurora"))
        assertEquals(listOf(AudioCommand.MoveHere("aurora")), AudioRuleEngine().on(AudioEvent.DeviceDisconnected(car), now(), move))
    }

    @Test
    fun `devices without rules are left alone`() {
        val e = AudioRuleEngine()
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.DeviceConnected(car, "Car stereo"), now(), AudioRules()))
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.DeviceDisconnected(car), now(), AudioRules()))
    }

    @Test
    fun `rules survive saving, and empty device rules are dropped`() {
        val rules = AudioRules(mediaLimit = 80, duringCalls = CallMusic.PAUSE)
            .withDevice(car, DeviceRules("Car stereo", connectVolume = 60, onDisconnect = DisconnectAction.PAUSE))
            .withDevice(buds, DeviceRules("Aurora Buds"))
        assertEquals(rules, AudioRules.decode(rules.encode()))
        assertTrue(buds !in rules.devices)
        assertEquals(AudioRules(), AudioRules.decode("not json"))
        assertEquals(AudioRules(), AudioRules.decode(null))
    }

    @Test
    fun `volume labels`() {
        assertEquals("about −14 dB", Volume.dbLabel(45))
        assertEquals("full volume", Volume.dbLabel(100))
        assertEquals("muted", Volume.dbLabel(0))
        assertEquals(9, Volume.toStep(60, 15))
        assertEquals(60, Volume.toPercent(9, 15))
    }

    @Test
    fun `a limit between two steps lands on the lower one`() {
        assertEquals(7, Volume.toStepAtMost(50, 15)) // 8 steps would read 53%, over the limit
        assertEquals(9, Volume.toStepAtMost(60, 15))
        assertEquals(5, Volume.toStepAtMost(Volume.toPercent(5, 15), 15)) // a volume read back stays put
        assertEquals(8, Volume.toStepAtMost(Volume.toPercent(8, 15), 15))
        assertEquals(0, Volume.toStepAtMost(0, 15))
    }

    @Test
    fun `quieter on a call halves the music, then mutes it, and the call end puts it back`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.LEAVE)
        e.on(AudioEvent.CallStarted, now(media = 60, inCall = true), rules)
        assertEquals(listOf(AudioCommand.SetMedia(30, fade = false)), e.on(AudioEvent.CallMusicQuieter, now(media = 60, inCall = true), rules))
        assertEquals(listOf(AudioCommand.SetMedia(0, fade = false)), e.on(AudioEvent.CallMusicQuieter, now(media = 6, inCall = true), rules))
        assertEquals(CallAdjustment(before = 60, paused = false), e.adjustment)
        assertEquals(listOf(AudioCommand.SetMedia(60, fade = true)), e.on(AudioEvent.CallEnded, now(media = 0), rules))
        assertEquals(false, e.adjustment.changed)
    }

    @Test
    fun `quieter and pause do nothing without a call`() {
        val e = AudioRuleEngine()
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.CallMusicQuieter, now(media = 60), AudioRules()))
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.CallMusicPause, now(playing = true), AudioRules()))
    }

    @Test
    fun `pause on a call plays again after it, and back to normal undoes everything now`() {
        val e = AudioRuleEngine()
        val rules = AudioRules(duringCalls = CallMusic.TURN_DOWN, callMusicLevel = 20, mediaLimit = 50)
        e.on(AudioEvent.CallStarted, now(media = 60, inCall = true), rules)
        assertEquals(listOf(AudioCommand.Pause), e.on(AudioEvent.CallMusicPause, now(media = 12, playing = true, inCall = true), rules))
        assertEquals(CallAdjustment(before = 60, paused = true), e.adjustment)
        // Back to normal: never above the limit, and the music plays again.
        assertEquals(
            listOf(AudioCommand.SetMedia(50, fade = true), AudioCommand.Play),
            e.on(AudioEvent.CallMusicRestore, now(media = 12, playing = false, inCall = true), rules),
        )
        assertEquals(emptyList<AudioCommand>(), e.on(AudioEvent.CallEnded, now(media = 50), rules))
    }
}
