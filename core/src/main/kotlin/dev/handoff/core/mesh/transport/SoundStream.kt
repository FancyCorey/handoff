package dev.handoff.core.mesh.transport

import dev.handoff.core.mesh.protocol.Ack
import dev.handoff.core.mesh.protocol.ErrorReply
import dev.handoff.core.mesh.protocol.PeerMessage
import dev.handoff.core.mesh.protocol.ProtocolCodec
import dev.handoff.core.mesh.protocol.SoundStreamOpen
import dev.handoff.core.mesh.security.Crypto
import dev.handoff.core.mesh.security.Handshake
import dev.handoff.core.mesh.security.HandshakeMode
import dev.handoff.core.mesh.security.IdentityProvider
import dev.handoff.core.mesh.security.SecureChannel
import dev.handoff.core.model.PeerId
import dev.handoff.core.store.TrustedPeerRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Where sound from a linked device plays (the Windows app). */
fun interface SoundSink {
    /** Starts playing sound from [from], or returns null to refuse it. */
    fun open(from: PeerId, sampleRate: Int, channels: Int): SoundSession?
}

/** Sound from one device while it plays. */
interface SoundSession : Closeable {
    /** True once this side stopped it: the connection is then closed. */
    val ended: Boolean

    /** One frame of 16-bit little-endian PCM. */
    fun write(pcm: ByteArray)
}

/** Sending this device's sound to a linked device. [send] blocks while the network is slow. */
class SoundOutlet internal constructor(private val socket: Socket, private val channel: SecureChannel) : Closeable {
    /** Sends one frame; false once the other side has stopped or gone. */
    fun send(pcm: ByteArray): Boolean = try {
        channel.send(pcm)
        true
    } catch (_: IOException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    override fun close() {
        runCatching { socket.close() }
    }
}

sealed interface SoundOpenResult {
    data class Playing(val outlet: SoundOutlet) : SoundOpenResult

    /** Reached, but it doesn't take sound: an older Handoff, or a device that never does. */
    data object NotSupported : SoundOpenResult

    data object Unreachable : SoundOpenResult
}

/**
 * Opens a sound stream to a linked device over the local network: the usual authenticated,
 * encrypted session, then [SoundStreamOpen], then PCM frames until [SoundOutlet.close].
 */
class SoundStreamClient(
    private val identity: IdentityProvider,
    private val trust: TrustedPeerRepository,
    private val directory: PeerDirectory,
    private val clock: () -> Long = System::currentTimeMillis,
    private val listenPort: () -> Int? = { null },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun open(peerId: PeerId, sampleRate: Int, channels: Int, timeoutMs: Int = 5_000): SoundOpenResult = withContext(io) {
        val trusted = trust.find(peerId) ?: return@withContext SoundOpenResult.Unreachable
        var result: SoundOpenResult = SoundOpenResult.Unreachable
        for (endpoint in directory.endpointsFor(peerId)) {
            result = attempt(endpoint, peerId, trusted.publicKey, sampleRate, channels, timeoutMs)
            if (result != SoundOpenResult.Unreachable) break
        }
        result
    }

    private fun attempt(endpoint: PeerEndpoint, peerId: PeerId, pinnedKey: ByteArray, sampleRate: Int, channels: Int, timeoutMs: Int): SoundOpenResult {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(endpoint.host, endpoint.port), timeoutMs)
            socket.tcpNoDelay = true
            socket.soTimeout = timeoutMs
            val din = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val dout = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val session = Handshake.client(
                din, dout, identity, HandshakeMode.SESSION, peerId, { Crypto.constantTimeEquals(it, pinnedKey) },
                listenPort = listenPort(),
            )
            if (!Handshake.awaitServerFinish(session).accepted) return SoundOpenResult.Unreachable.also { socket.close() }
            val open = SoundStreamOpen(PeerMessage.newCommandId(), clock(), identity.identity().peerId.value, sampleRate, channels)
            session.channel.send(ProtocolCodec.encode(open))
            val reply = session.channel.receive()?.let { runCatching { ProtocolCodec.decode(it) }.getOrNull() }
            return when {
                reply is Ack && reply.inReplyTo == open.commandId && reply.senderPeerId == peerId.value -> {
                    directory.onContactSucceeded(peerId, endpoint.host, endpoint.port)
                    // Writes may wait on a slow network; nothing is read from here on.
                    socket.soTimeout = 0
                    SoundOpenResult.Playing(SoundOutlet(socket, session.channel))
                }
                reply is ErrorReply || reply == null -> SoundOpenResult.NotSupported.also { socket.close() }
                else -> SoundOpenResult.NotSupported.also { socket.close() }
            }
        } catch (e: Exception) {
            runCatching { socket.close() }
            return SoundOpenResult.Unreachable
        }
    }
}
