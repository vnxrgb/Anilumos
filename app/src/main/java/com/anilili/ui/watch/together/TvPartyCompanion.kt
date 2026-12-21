package com.anilili.ui.watch.together

import com.anilili.data.pairing.localPairingAddresses
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

private const val PREFIX = "anilumos-tv-party:v1:"
private const val MAX_FRAME = 24_000
private const val PAIR_WINDOW_MS = 120_000L
private val companionJson = Json { ignoreUnknownKeys = true }

/** Only numeric RFC1918 addresses; QR input cannot direct the client to DNS or public services. */
internal fun isCompanionAddress(address: String): Boolean {
    val parts = address.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { part ->
        part.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == part } ?: return false
    }
    return octets[0] == 10 || (octets[0] == 172 && octets[1] in 16..31) ||
        (octets[0] == 192 && octets[1] == 168)
}

internal class TvCompanionInvite(val addresses: List<String>, val port: Int, internal val key: ByteArray) {
    fun encode(): String = PREFIX + addresses.joinToString(",") + ":" + port + ":" + key.toByteString().base64Url().trimEnd('=')
    override fun toString(): String = "TV companion invitation [redacted]"
    companion object {
        fun parse(text: String): TvCompanionInvite? {
            if (!text.startsWith(PREFIX) || text.length > 240) return null
            val pieces = text.removePrefix(PREFIX).split(':')
            if (pieces.size != 3) return null
            val addresses = pieces[0].split(',')
            if (addresses.size !in 1..4 || addresses.any { !isCompanionAddress(it) }) return null
            val port = pieces[1].toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
            val key = pieces[2].decodeBase64()?.toByteArray()?.takeIf { it.size == 32 } ?: return null
            return TvCompanionInvite(addresses.distinct(), port, key)
        }
    }
}

@Serializable
internal data class TvCompanionCommand(val client: String, val action: String = "status", val value: String = "")
@Serializable
internal data class TvCompanionPerson(val id: String, val name: String)
@Serializable
internal data class TvCompanionState(
    val active: Boolean = false,
    val code: String = "",
    val status: String = "",
    val control: String = "",
    val canControl: Boolean = false,
    val hosting: Boolean = false,
    val playing: Boolean = false,
    val position: Long = 0,
    val floating: Boolean = true,
    val members: List<String> = emptyList(),
    val chat: List<String> = emptyList(),
    val requests: List<TvCompanionPerson> = emptyList(),
    val delegates: List<TvCompanionPerson> = emptyList(),
    val accepted: Boolean = true,
)

/** One local phone per TV room. A new challenge and direction-specific AAD protect
 * every request/response against replay. The room's own Nostr credentials never leave the TV. */
internal class TvCompanionServer private constructor(
    private val socket: ServerSocket,
    val invite: TvCompanionInvite,
    private val main: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Main.immediate,
) : Closeable {
    private var job: Job? = null
    @Volatile private var closed = false
    @Volatile private var currentSocket: Socket? = null
    private var clientId: String? = null
    var paired by mutableStateOf(false)
        private set

    fun start(scope: CoroutineScope, handle: (TvCompanionCommand) -> TvCompanionState, ended: () -> Unit) {
        var lastContact = System.nanoTime()
        job = scope.launch(Dispatchers.IO) {
            try {
                while (isActive && !closed) {
                    if ((System.nanoTime() - lastContact) / 1_000_000 >= PAIR_WINDOW_MS) break
                    val peer = try { socket.accept() } catch (_: SocketTimeoutException) { continue }
                    currentSocket = peer
                    try {
                        peer.use {
                            if (closed || !isCompanionAddress(peer.inetAddress.hostAddress.orEmpty())) return@use
                            peer.soTimeout = 2_500
                            val input = DataInputStream(peer.getInputStream())
                            val output = DataOutputStream(peer.getOutputStream())
                            val challenge = PartyCrypto.roomKey().toByteString().hex()
                            output.writeUTF(challenge); output.flush()
                            val frame = input.readUTF().takeIf { it.length <= MAX_FRAME } ?: return@use
                            val plain = PartyCrypto.open(invite.key, "tv-party/v1/$challenge/request", frame) ?: return@use
                            val request = companionJson.decodeFromString<TvCompanionCommand>(plain.decodeToString())
                            if (request.client.length != 36 || request.value.length > 500) return@use
                            val result = withContext(main) {
                                if (closed || (clientId != null && clientId != request.client)) {
                                    TvCompanionState(status = "TV is paired to another phone", accepted = false)
                                } else {
                                    val state = handle(request)
                                    if (state.active) { clientId = request.client; paired = true; lastContact = System.nanoTime() }
                                    state
                                }
                            }
                            val response = PartyCrypto.seal(invite.key, "tv-party/v1/$challenge/response",
                                companionJson.encodeToString(TvCompanionState.serializer(), result).encodeToByteArray())
                            if (response.length <= MAX_FRAME) { output.writeUTF(response); output.flush() }
                            if (request.action == "disconnect" && request.client == clientId) closeSockets()
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Invalid/expired connection; never log bearer data. */ }
                    finally { currentSocket = null }
                }
            } catch (_: java.io.IOException) {
                // Network teardown closes this listener. The TV can start a new pairing.
            } finally {
                closeSockets()
                withContext(main) { ended() }
            }
        }
    }

    private fun closeSockets() {
        closed = true
        runCatching { socket.close() }
        runCatching { currentSocket?.close() }
    }

    override fun close() {
        closeSockets()
        job?.cancel()
    }

    companion object {
        fun open(main: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Main.immediate): TvCompanionServer? {
            val addresses = localPairingAddresses().map { it.second }.filter(::isCompanionAddress).distinct().take(4)
            if (addresses.isEmpty()) return null
            val socket = runCatching { ServerSocket() }.getOrNull() ?: return null
            return try {
                socket.soTimeout = 1_000
                socket.bind(InetSocketAddress(0))
                TvCompanionServer(socket, TvCompanionInvite(addresses, socket.localPort, PartyCrypto.roomKey()), main)
            } catch (_: Exception) { socket.close(); null }
        }
    }
}

internal class TvCompanionClient(private val invite: TvCompanionInvite) {
    private val clientId = UUID.randomUUID().toString()
    private var connectedAddress: String? = null
    suspend fun send(action: String = "status", value: String = ""): TvCompanionState = withContext(Dispatchers.IO) {
        // Do not retry a mutating command: a response can be lost after its action succeeded.
        val addresses = if (action == "status") (listOfNotNull(connectedAddress) + invite.addresses).distinct()
            else listOfNotNull(connectedAddress)
        for (address in addresses) {
            try {
                val result = Socket().use { socket ->
                    socket.connect(InetSocketAddress(address, invite.port), 1_500)
                    socket.soTimeout = 3_000
                    val input = DataInputStream(socket.getInputStream())
                    val output = DataOutputStream(socket.getOutputStream())
                    val challenge = input.readUTF()
                    require(challenge.length == 64 && challenge.all { it in "0123456789abcdef" })
                    val command = companionJson.encodeToString(TvCompanionCommand.serializer(), TvCompanionCommand(clientId, action, value))
                    output.writeUTF(PartyCrypto.seal(invite.key, "tv-party/v1/$challenge/request", command.encodeToByteArray()))
                    output.flush()
                    val response = input.readUTF()
                    val plain = requireNotNull(PartyCrypto.open(invite.key, "tv-party/v1/$challenge/response", response))
                    companionJson.decodeFromString<TvCompanionState>(plain.decodeToString())
                }
                connectedAddress = address
                return@withContext result
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Try another local interface only for status. */ }
        }
        error("Cannot reach TV. Keep both devices on the same network and pair again if needed.")
    }
}
