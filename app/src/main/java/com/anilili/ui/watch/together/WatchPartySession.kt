package com.anilili.ui.watch.together

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
internal data class PartyFrame(
    val type: String,
    val anime: Int,
    val sequence: Long,
    val timestamp: Long,
    val name: String = "",
    val episode: String = "",
    val position: Long = 0,
    val duration: Long = 0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    val message: String = "",
    val recipient: String = "",
    val nonce: String = "",
    val members: Int = 1,
)

internal data class PartyChat(val id: String, val name: String, val message: String, val mine: Boolean)
internal data class PartyUi(
    val code: String = "",
    val hosting: Boolean = false,
    val relays: Int = 0,
    val hostReady: Boolean = false,
    val memberCount: Int = 1,
    val status: String = "",
    val chat: List<PartyChat> = emptyList(),
) {
    val active: Boolean get() = code.isNotEmpty()
}

internal fun partyTargetPosition(frame: PartyFrame, receivedAt: Long, now: Long): Long {
    val elapsed = if (frame.playing) (now - receivedAt).coerceIn(0, 15_000) else 0
    return (frame.position + (elapsed * frame.speed).toLong()).coerceIn(0, 24 * 60 * 60 * 1_000L)
}

/**
 * One room per native anime watch route. All player and UI access is on the main dispatcher.
 * The relay transport only receives small encrypted frames; it never sees media URLs or video.
 */
class WatchPartySession(private val anime: Int, private val scope: CoroutineScope) {
    private data class Binding(val player: Player, val episode: String, val mediaId: String)
    private data class Peer(val name: String, val seenAt: Long)
    private data class Remote(val frame: PartyFrame, val receivedAt: Long)

    internal var ui by mutableStateOf(PartyUi())
        private set
    var remoteEpisode by mutableStateOf<String?>(null)
        private set
    val isActive: Boolean get() = ui.active
    val isGuest: Boolean get() = ui.active && !ui.hosting

    private var room: RoomCode? = null
    private var secret: ByteArray? = null
    private var publicKey = ""
    private var hostKey: String? = null
    private var nickname = ""
    private var nonce = ""
    private var sequence = 0L
    private var pool: RelayPool? = null
    private val jobs = mutableListOf<Job>()
    private val peers = mutableMapOf<String, Peer>()
    private val lastSequence = mutableMapOf<String, Long>()
    private var binding: Binding? = null
    private var remote: Remote? = null
    private var lastHostAt = 0L
    private var lastSentAt = 0L
    private var lastPresenceAt = 0L
    private var lastSeekAt = 0L
    private var lastState: PartyFrame? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (ui.hosting && ui.active && binding?.player === player) publishState(force = false)
        }
    }

    fun bind(player: Player, episode: String, mediaId: String): () -> Unit {
        binding?.player?.let { runCatching { it.removeListener(listener) } }
        val next = Binding(player, episode, mediaId)
        binding = next
        player.addListener(listener)
        if (isGuest) {
            player.pause()
            follow()
        } else if (ui.hosting) publishState(force = true)
        return {
            if (binding === next) {
                runCatching { player.removeListener(listener) }
                binding = null
            }
        }
    }

    fun create(name: String) = start(RoomCode.generate(), name, true)
    fun join(code: String, name: String) {
        val parsed = RoomCode.parse(code)
        if (parsed == null) {
            ui = ui.copy(status = "Enter the 12-character invitation code.")
            return
        }
        start(parsed, name, false)
    }

    private fun start(code: RoomCode, name: String, hosting: Boolean) {
        leave()
        nickname = name.trim().take(24).ifEmpty { if (hosting) "Host" else "Guest" }
        room = code
        secret = Secp256k1.secret()
        publicKey = Secp256k1.publicKey(checkNotNull(secret)).toHex()
        hostKey = publicKey.takeIf { hosting }
        nonce = UUID.randomUUID().toString()
        ui = PartyUi(code = code.pretty, hosting = hosting, status = "Connecting to free relays…")
        lastHostAt = elapsed()
        if (!hosting) binding?.player?.pause()

        val filter = buildJsonObject {
            put("kinds", buildJsonArray { add(JsonPrimitive(KIND)) })
            put("#t", buildJsonArray { add(JsonPrimitive(code.tag)) })
            put("since", System.currentTimeMillis() / 1000 - 30)
            put("limit", 0)
        }
        val connectedPool = RelayPool(RELAYS, filter, client, scope)
        pool = connectedPool
        jobs += scope.launch {
            connectedPool.events.collect { incoming -> if (pool === connectedPool) receive(incoming.event) }
        }
        jobs += scope.launch {
            connectedPool.connected.collect { count ->
                if (pool !== connectedPool) return@collect
                ui = ui.copy(relays = count)
                if (count > 0) {
                    if (hosting) publishState(force = true) else announce(force = true)
                }
            }
        }
        jobs += scope.launch {
            while (pool === connectedPool) {
                if (ui.hosting) {
                    peers.entries.removeAll { elapsed() - it.value.seenAt > 45_000 }
                    publishState(force = elapsed() - lastSentAt >= HEARTBEAT_MS)
                    ui = ui.copy(
                        memberCount = 1 + peers.size,
                        hostReady = ui.relays > 0,
                        status = if (ui.relays > 0) "Room open · host controls playback" else "Reconnecting to relays…",
                    )
                } else {
                    announce(force = false)
                    val online = hostKey != null && elapsed() - lastHostAt < HOST_TIMEOUT_MS && ui.relays > 0
                    if (!online) {
                        if (ui.hostReady) binding?.player?.pause()
                        ui = ui.copy(hostReady = false, status = when {
                            ui.relays == 0 -> "Reconnecting to relays…"
                            hostKey == null -> "Waiting for the host…"
                            else -> "Host disconnected · waiting to resync"
                        })
                    } else {
                        follow()
                    }
                }
                delay(350)
            }
        }
        connectedPool.start()
    }

    private fun snapshot(): PartyFrame? {
        val b = binding ?: return null
        if (b.player.currentMediaItem?.mediaId != b.mediaId) return null
        val p = b.player
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
        return PartyFrame(
            type = "state", anime = anime, sequence = 0, timestamp = 0,
            episode = b.episode, position = p.currentPosition.coerceAtLeast(0),
            duration = duration, playing = p.playWhenReady && p.playbackState == Player.STATE_READY,
            speed = p.playbackParameters.speed.coerceIn(0.25f, 4f), members = peers.size + 1,
        )
    }

    private fun publishState(force: Boolean) {
        if (!ui.hosting || ui.relays == 0) return
        val snapshot = snapshot() ?: return
        val now = elapsed()
        val last = lastState
        val changed = last == null || last.episode != snapshot.episode ||
            last.playing != snapshot.playing || last.speed != snapshot.speed ||
            abs(snapshot.position - partyTargetPosition(last, lastSentAt, now)) >= 1_500
        if (!force && (!changed || now - lastSentAt < 500)) return
        if (send(snapshot)) {
            lastState = snapshot
            lastSentAt = now
        }
    }

    private fun announce(force: Boolean) {
        if (!isGuest || ui.relays == 0) return
        val delayMs = if (hostKey == null) 4_000L else 15_000L
        if (!force && elapsed() - lastPresenceAt < delayMs) return
        if (send(PartyFrame(if (hostKey == null) "hello" else "here", anime, 0, 0, nonce = nonce))) {
            lastPresenceAt = elapsed()
        }
    }

    private fun send(frame: PartyFrame): Boolean {
        val transport = pool ?: return false
        val key = secret ?: return false
        val code = room ?: return false
        return runCatching {
            val payload = frame.copy(sequence = ++sequence, timestamp = System.currentTimeMillis(), name = nickname)
            val event = NostrEvent.signed(key, KIND, listOf(listOf("t", code.tag)), code.seal(json.encodeToString(PartyFrame.serializer(), payload)))
            transport.publish(event) > 0
        }.getOrDefault(false)
    }

    private fun receive(event: NostrEvent) {
        val code = room ?: return
        if (event.pubkey == publicKey || event.kind != KIND || listOf("t", code.tag) !in event.tags) return
        val frame = runCatching {
            val plain = code.open(event.content) ?: return
            json.decodeFromString(PartyFrame.serializer(), plain)
        }.getOrNull() ?: return
        if (frame.sequence <= 0 || frame.timestamp !in (System.currentTimeMillis() - 90_000)..(System.currentTimeMillis() + 90_000) ||
            frame.name.length > 24 || frame.episode.length > 24 || frame.message.length > MAX_CHAT ||
            frame.position !in 0..86_400_000L || frame.duration !in 0..86_400_000L ||
            frame.speed !in 0.25f..4f || frame.members !in 1..1_000) return
        if (frame.sequence <= (lastSequence[event.pubkey] ?: 0L)) return
        // Cap untrusted session identities so an invited member cannot fill memory indefinitely.
        if (lastSequence.size >= 128 && event.pubkey !in lastSequence) return
        lastSequence[event.pubkey] = frame.sequence
        if (ui.hosting && frame.type == "hello") {
            if (frame.anime != anime) {
                send(PartyFrame("wrong", anime, 0, 0, recipient = event.pubkey, nonce = frame.nonce))
                return
            }
            if (peers.size >= MAX_GUESTS && event.pubkey !in peers) {
                send(PartyFrame("full", anime, 0, 0, recipient = event.pubkey, nonce = frame.nonce))
                return
            }
            val snap = snapshot() ?: return
            peers[event.pubkey] = Peer(frame.name, elapsed())
            send(snap.copy(type = "welcome", recipient = event.pubkey, nonce = frame.nonce, members = peers.size + 1))
            return
        }
        if (isGuest && hostKey == null && frame.recipient == publicKey && frame.nonce == nonce) {
            if (frame.type == "wrong" || frame.type == "full") {
                val reason = if (frame.type == "wrong") "Open the same anime as the host, then join again." else "This preview room is full."
                leave()
                ui = ui.copy(status = reason)
                return
            }
            if (frame.type == "welcome" && frame.anime == anime && frame.episode.isNotBlank()) {
                hostKey = event.pubkey
                acceptState(frame)
                return
            }
        }
        if (frame.anime != anime) return
        if (ui.hosting) {
            if (event.pubkey !in peers) return
            peers[event.pubkey] = Peer(frame.name, elapsed())
        }
        when (frame.type) {
            "state" -> if (isGuest && event.pubkey == hostKey) acceptState(frame)
            "here" -> Unit
            "chat" -> if (ui.hosting || hostKey != null) appendChat(event.id, frame.name, frame.message, false)
            "bye" -> {
                if (ui.hosting) peers.remove(event.pubkey)
                else if (event.pubkey == hostKey) {
                    binding?.player?.pause()
                    leave()
                    ui = ui.copy(status = "The host closed the room.")
                }
            }
        }
    }

    private fun acceptState(frame: PartyFrame) {
        if (frame.episode.isBlank()) return
        val now = elapsed()
        val networkDelay = (System.currentTimeMillis() - frame.timestamp).coerceIn(0, 1_500)
        remote = Remote(frame, now - networkDelay)
        lastHostAt = now
        remoteEpisode = frame.episode
        ui = ui.copy(hostReady = true, memberCount = frame.members, status = "Following host")
        follow()
    }

    private fun follow(force: Boolean = false) {
        if (!isGuest || !ui.hostReady) return
        val target = remote ?: return
        val b = binding ?: return
        val player = b.player
        if (b.episode != target.frame.episode) {
            player.pause()
            ui = ui.copy(status = "Opening host's episode…")
            return
        }
        if (player.currentMediaItem?.mediaId != b.mediaId || player.playbackState == Player.STATE_IDLE) return
        val duration = player.duration
        if (duration != C.TIME_UNSET && duration > 0 && target.frame.duration > 0 &&
            abs(duration - target.frame.duration) > 20_000) {
            player.pause()
            ui = ui.copy(status = "Different episode cut · try another source")
            return
        }
        val position = partyTargetPosition(target.frame, target.receivedAt, elapsed())
            .let { if (duration > 0 && duration != C.TIME_UNSET) it.coerceAtMost(duration) else it }
        val now = elapsed()
        if ((force || abs(player.currentPosition - position) > 1_200) &&
            (force || now - lastSeekAt > 2_000) && player.playbackState != Player.STATE_BUFFERING) {
            player.seekTo(position)
            lastSeekAt = now
        }
        if (abs(player.playbackParameters.speed - target.frame.speed) > 0.01f) {
            player.setPlaybackSpeed(target.frame.speed)
        }
        if (player.playWhenReady != target.frame.playing) player.playWhenReady = target.frame.playing
        ui = ui.copy(status = "Following host")
    }

    fun resync() {
        if (ui.hosting) publishState(force = true) else follow(force = true)
    }

    fun chat(message: String) {
        val text = message.trim().take(MAX_CHAT)
        if (text.isBlank() || !ui.active || ui.relays == 0 || (!ui.hosting && !ui.hostReady)) return
        if (send(PartyFrame("chat", anime, 0, 0, message = text))) {
            appendChat(UUID.randomUUID().toString(), nickname, text, true)
        } else {
            ui = ui.copy(status = "Message could not be sent · reconnecting")
        }
    }

    private fun appendChat(id: String, name: String, message: String, mine: Boolean) {
        if (message.isBlank()) return
        ui = ui.copy(chat = (ui.chat + PartyChat(id, name.ifBlank { "Guest" }, message, mine)).takeLast(100))
    }

    fun leave() {
        if (ui.active) send(PartyFrame("bye", anime, 0, 0))
        jobs.forEach { it.cancel() }
        jobs.clear()
        pool?.stop()
        pool = null
        secret?.fill(0)
        secret = null
        room = null
        hostKey = null
        publicKey = ""
        nonce = ""
        sequence = 0
        peers.clear()
        lastSequence.clear()
        remote = null
        remoteEpisode = null
        lastState = null
        lastSentAt = 0
        lastPresenceAt = 0
        lastSeekAt = 0
        ui = PartyUi()
    }

    fun dispose() {
        leave()
        binding?.player?.removeListener(listener)
        binding = null
    }

    private fun elapsed(): Long = SystemClock.elapsedRealtime()

    companion object {
        // Ephemeral NIP-01 kind, isolated by a random encrypted tag. No persistent relay records requested.
        private const val KIND = 21673
        private const val HEARTBEAT_MS = 4_000L
        private const val HOST_TIMEOUT_MS = 18_000L
        private const val MAX_GUESTS = 7
        private const val MAX_CHAT = 500
        private val RELAYS = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
        private val json = Json { ignoreUnknownKeys = true }
        private val client = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build()
    }
}
