package dev.handoff.desktop.sound

import dev.handoff.core.mesh.transport.SoundSession
import dev.handoff.core.mesh.transport.SoundSink
import dev.handoff.core.model.PeerId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Plays a linked device's sound through Windows' current output (whatever is connected here).
 * One device at a time: a new one replaces the one playing.
 *
 * Latency is kept short and steady: playback starts once [START_MS] is buffered, and a frame that
 * would push the buffer past [MAX_MS] is dropped, so a slow network or two slightly different
 * clocks never let the delay grow.
 */
class DesktopSoundPlayer(private val nameOf: (PeerId) -> String?) : SoundSink {
    data class Playing(val peerId: PeerId, val name: String)

    private val _playing = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = _playing.asStateFlow()

    @Volatile private var current: Session? = null

    /** Stop on this PC: the phone's stream ends and it stops too. */
    fun stop() {
        current?.ended = true
        current?.close()
    }

    @Synchronized
    override fun open(from: PeerId, sampleRate: Int, channels: Int): SoundSession? {
        if (sampleRate !in 8_000..96_000 || channels !in 1..2) return null
        current?.let { it.ended = true; it.close() }
        val format = AudioFormat(sampleRate.toFloat(), 16, channels, true, false)
        val line = runCatching { AudioSystem.getSourceDataLine(format) }.getOrNull() ?: return null
        val bytesPerMs = sampleRate * channels * 2 / 1000
        if (runCatching { line.open(format, bytesPerMs * MAX_MS) }.isFailure) return null
        return Session(from, line, bytesPerMs).also {
            current = it
            _playing.value = Playing(from, nameOf(from) ?: "a linked device")
        }
    }

    private inner class Session(val from: PeerId, private val line: SourceDataLine, private val bytesPerMs: Int) : SoundSession {
        @Volatile override var ended = false
        private var started = false
        private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

        override fun write(pcm: ByteArray) {
            if (ended || pcm.isEmpty()) return
            val usable = pcm.size - pcm.size % (line.format.frameSize)
            if (line.available() < usable) return // full: drop rather than fall behind
            line.write(pcm, 0, usable)
            if (!started && line.bufferSize - line.available() >= bytesPerMs * START_MS) {
                line.start()
                started = true
            }
        }

        // Not synchronized on the session: [open] holds the player's lock while closing the old one.
        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { line.stop(); line.flush(); line.close() }
            synchronized(this@DesktopSoundPlayer) {
                if (current === this) {
                    current = null
                    _playing.value = null
                }
            }
        }
    }

    private companion object {
        const val START_MS = 120
        const val MAX_MS = 400
    }
}
