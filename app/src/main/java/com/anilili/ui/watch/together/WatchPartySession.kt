package com.anilili.ui.watch.together

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.channels.BufferOverflow
import java.security.KeyPair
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
    val participants: List<String> = emptyList(),
    val exchange: String = "",
    val wrapped: String = "",
)

internal data class PartyJoinRequest(val id: String, val name: String)
internal data class PartyChat(val id: String, val name: String, val message: String, val mine: Boolean)
internal data class PartyUi(
    val code: String = "",
    val hosting: Boolean = false,
    val relays: Int = 0,
    val hostReady: Boolean = false,
    val memberCount: Int = 1,
    val status: String = "",
    val chat: List<PartyChat> = emptyList(),
    val participants: List<String> = emptyList(),
    val synced: Boolean = false,
    val requests: List<PartyJoinRequest> = emptyList(),
) {
    val active: Boolean get() = code.isNotEmpty()
}

internal fun partyTargetPosition(frame: PartyFrame, receivedAt: Long, now: Long): Long {
    val elapsed = if (frame.playing) (now - receivedAt).coerceIn(0, 15_000) else 0
    return (frame.position + (elapsed * frame.speed).toLong()).coerceIn(0, 24 * 60 * 60 * 1_000L)
}

internal data class PartyDestination(val animeId: Int, val episode: String)
internal val LocalWatchParty = staticCompositionLocalOf<WatchPartySession?> { null }
internal val LocalOpenWatchPartyLobby = staticCompositionLocalOf<(() -> Unit)?> { null }

internal fun canonicalPartyEpisode(value: String): String = value.trim().toDoubleOrNull()
    ?.takeIf { it.isFinite() && it >= 0 && it <= 100_000 }
    ?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""

/**
 * One room per mobile app session, with a native anime player attached when available. All player and UI access is on the main dispatcher.
 * The relay transport only receives small encrypted frames; it never sees media URLs or video.
 */
class WatchPartySession(private var anime: Int, private val scope: CoroutineScope, initialFloatingComments: Boolean = true, private val saveFloatingComments: (Boolean) -> Unit = {}) {
    private data class Binding(val player: Player, val animeId: Int, val episode: String, val mediaId: String)
    private data class Peer(val name: String, val seenAt: Long)
    private data class Remote(val frame: PartyFrame, val receivedAt: Long)
    private data class PendingGuest(val name: String, val nonce: String, val exchange: String, val seenAt: Long)

    internal var ui by mutableStateOf(PartyUi())
        private set
    var remoteEpisode by mutableStateOf<String?>(null)
        private set
    internal var destination by mutableStateOf<PartyDestination?>(null)
        private set
    internal var panelVisible by mutableStateOf(false)
        private set
    internal var canHost by mutableStateOf(false)
        private set
    internal var floatingComments by mutableStateOf(initialFloatingComments)
        private set
    internal fun setFloatingComments(enabled: Boolean) {
        floatingComments = enabled
        saveFloatingComments(enabled)
    }
    internal var quickComposerVisible by mutableStateOf(false)
        private set
    internal fun openQuickComposer() { if (isActive) quickComposerVisible = true }
    internal fun closeQuickComposer() { quickComposerVisible = false }
    private val _liveChat = MutableSharedFlow<PartyChat>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    internal val liveChat = _liveChat.asSharedFlow()
    internal fun openPanel() { quickComposerVisible = false; panelVisible = true }
    internal fun closePanel() { panelVisible = false }
    internal fun consumeDestination() { destination = null }
    internal fun matchesAnime(id: Int): Boolean = anime == id
    internal fun leaveForRoute(id: Int) {
        if (isActive && anime == id) { leave(); closePanel() }
        else if (!isActive) closePanel()
    }
    val isActive: Boolean get() = ui.active
    val isGuest: Boolean get() = ui.active && !ui.hosting

    private var room: RoomCode? = null
    private var roomKey: ByteArray? = null
    private var exchange: KeyPair? = null
    private var waitingApproval = false
    private val pendingGuests = linkedMapOf<String, PendingGuest>()
    private val approvedGuests = linkedMapOf<String, PendingGuest>()
    private var secret: ByteArray? = null
    private var publicKey = ""
    private var hostKey: String? = null
    private var acceptedHostKey: String? = null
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

    fun bind(player: Player, animeId: Int, episode: String, mediaId: String): () -> Unit {
        binding?.player?.let { runCatching { it.removeListener(listener) } }
        val next = Binding(player, animeId, canonicalPartyEpisode(episode), mediaId)
        binding = next
        canHost = next.episode.isNotEmpty()
        player.addListener(listener)
        if (isGuest && animeId == anime) {
            player.pause()
            follow()
        } else if (ui.hosting) publishState(force = true)
        return {
            if (binding === next) {
                runCatching { player.removeListener(listener) }
                binding = null
                canHost = false
            }
        }
    }

    fun create(name: String) {
        val b = binding ?: return
        if (b.episode.isBlank() || b.player.currentMediaItem?.mediaId != b.mediaId) {
            ui = ui.copy(status = "Wait for the video to load before starting a room.")
            return
        }
        start(PartyInvitation(RoomCode.generate(), PartyCrypto.roomKey()), name, true)
    }
    fun join(code: String, name: String) {
        val parsed = PartyInvitation.parse(code)
        if (parsed == null) {
            ui = ui.copy(status = "Enter a room code or invitation link.")
            return
        }
        start(parsed, name, false)
    }

    internal fun invitationUrl(): String? = room?.let { code ->
        PartyInvitation(code, roomKey.takeIf { ui.hosting }).toUrl()
    }

    private fun start(invite: PartyInvitation, name: String, hosting: Boolean) {
        leave()
        val code = invite.code
        roomKey = invite.roomKey
        if (!code.legacy && (hosting || roomKey == null)) {
            exchange = runCatching { PartyCrypto.exchangeKey() }.getOrElse {
                roomKey?.fill(0)
                roomKey = null
                ui = ui.copy(status = "Could not initialize the private room. Try again.")
                return
            }
        }
        anime = if (hosting) binding?.animeId ?: return else 0
        nickname = name.trim().take(24).ifEmpty { if (hosting) "Host" else "Guest" }
        room = code
        secret = Secp256k1.secret()
        publicKey = Secp256k1.publicKey(checkNotNull(secret)).toHex()
        hostKey = publicKey.takeIf { hosting }
        nonce = UUID.randomUUID().toString()
        ui = PartyUi(code = code.pretty, hosting = hosting, status = "Connecting…", participants = listOf(nickname))
        lastHostAt = elapsed()
        val joinedAt = lastHostAt
        if (hosting) openPanel()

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
                    val requestsChanged = pendingGuests.entries.removeAll { elapsed() - it.value.seenAt > 75_000 }
                    approvedGuests.entries.removeAll { elapsed() - it.value.seenAt > 75_000 }
                    if (requestsChanged) refreshRequests()
                    publishState(force = elapsed() - lastSentAt >= HEARTBEAT_MS)
                    ui = ui.copy(
                        memberCount = 1 + peers.size,
                        hostReady = ui.relays > 0,
                        participants = members(),
                        synced = ui.relays > 0 && peers.isNotEmpty(),
                        status = if (ui.relays == 0) "Reconnecting…" else if (peers.isEmpty()) "Waiting for friends" else "Room open",
                    )
                } else {
                    if (hostKey == null && elapsed() - joinedAt > (if (waitingApproval) 90_000L else 30_000L)) {
                        leave()
                        ui = ui.copy(status = "Could not find the room. Check the code and try again.")
                        break
                    }
                    announce(force = false)
                    val online = hostKey != null && elapsed() - lastHostAt < HOST_TIMEOUT_MS && ui.relays > 0
                    if (!online) {
                        if (ui.hostReady) binding?.player?.pause()
                        ui = ui.copy(hostReady = false, synced = false, status = when {
                            ui.relays == 0 -> "Reconnecting…"
                            hostKey == null -> if (waitingApproval) "Waiting for host approval…" else "Waiting for the host…"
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

    private fun members(): List<String> = listOf(nickname) + peers.values.map { it.name.ifBlank { "Guest" } }

    private fun snapshot(): PartyFrame? {
        val b = binding ?: return null
        if (b.animeId != anime || b.episode.isEmpty() || b.player.currentMediaItem?.mediaId != b.mediaId) return null
        val p = b.player
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
        return PartyFrame(
            type = "state", anime = anime, sequence = 0, timestamp = 0,
            episode = b.episode, position = p.currentPosition.coerceAtLeast(0),
            duration = duration, playing = p.playWhenReady && p.playbackState == Player.STATE_READY,
            speed = p.playbackParameters.speed.coerceIn(0.25f, 4f), members = peers.size + 1, participants = members(),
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
        val code = room ?: return
        val discovery = !code.legacy && roomKey == null && hostKey == null
        val publicExchange = if (discovery) exchange?.let(PartyCrypto::publicExchange) ?: return else ""
        if (send(PartyFrame(if (hostKey == null) "hello" else "here", anime, 0, 0,
                nonce = nonce, exchange = publicExchange), handshake = discovery)) {
            lastPresenceAt = elapsed()
        }
    }

    private fun send(frame: PartyFrame, handshake: Boolean = false): Boolean {
        val transport = pool ?: return false
        val key = secret ?: return false
        val code = room ?: return false
        return runCatching {
            val payload = frame.copy(sequence = ++sequence, timestamp = System.currentTimeMillis(), name = nickname)
            val plain = json.encodeToString(PartyFrame.serializer(), payload)
            val sealed = when {
                code.legacy -> code.seal(plain)
                handshake -> "h2:" + code.seal(plain)
                else -> "p2:" + PartyCrypto.seal(roomKey ?: return false, code.tag, plain.toByteArray())
            }
            val event = NostrEvent.signed(key, KIND, listOf(listOf("t", code.tag)), sealed)
            transport.publish(event) > 0
        }.getOrDefault(false)
    }

    private fun receive(event: NostrEvent) {
        val code = room ?: return
        if (event.pubkey == publicKey || event.kind != KIND || listOf("t", code.tag) !in event.tags) return
        val handshake = !code.legacy && event.content.startsWith("h2:")
        val frame = runCatching {
            val plain = when {
                code.legacy -> code.open(event.content)
                handshake -> code.open(event.content.substring(3))
                event.content.startsWith("p2:") -> roomKey?.let { PartyCrypto.open(it, code.tag, event.content.substring(3)) }?.decodeToString()
                else -> null
            } ?: return
            json.decodeFromString(PartyFrame.serializer(), plain)
        }.getOrNull() ?: return
        if (frame.sequence <= 0 || frame.timestamp !in (System.currentTimeMillis() - 90_000)..(System.currentTimeMillis() + 90_000) ||
            frame.name.length > 24 || frame.episode.length > 24 || frame.message.length > MAX_CHAT ||
            frame.exchange.length > 180 || frame.wrapped.length > 256 || frame.nonce.length > 64 || frame.recipient.length > 64 ||
            frame.position !in 0..86_400_000L || frame.duration !in 0..86_400_000L ||
            frame.speed !in 0.25f..4f || frame.members !in 1..8 || frame.participants.size > 8 || frame.participants.any { it.length > 24 }) return
        if (handshake && !validHandshake(frame, event.pubkey)) return
        if (frame.sequence <= (lastSequence[event.pubkey] ?: 0L)) return
        // Cap untrusted session identities so an invited member cannot fill memory indefinitely.
        if (lastSequence.size >= 128 && event.pubkey !in lastSequence) return
        lastSequence[event.pubkey] = frame.sequence
        if (handshake) {
            receiveHandshake(frame, event.pubkey)
            return
        }
        if (ui.hosting && frame.type == "hello") {
            if (frame.anime != 0 && frame.anime != anime) {
                send(PartyFrame("wrong", anime, 0, 0, recipient = event.pubkey, nonce = frame.nonce))
                return
            }
            if (peers.size >= MAX_GUESTS && event.pubkey !in peers) {
                send(PartyFrame("full", anime, 0, 0, recipient = event.pubkey, nonce = frame.nonce))
                return
            }
            val snap = snapshot() ?: return
            pendingGuests.remove(event.pubkey)
            approvedGuests.remove(event.pubkey)
            refreshRequests()
            peers[event.pubkey] = Peer(frame.name, elapsed())
            send(snap.copy(type = "welcome", recipient = event.pubkey, nonce = frame.nonce, members = peers.size + 1, participants = members()))
            return
        }
        if (isGuest && hostKey == null && frame.recipient == publicKey && frame.nonce == nonce && (acceptedHostKey == null || acceptedHostKey == event.pubkey)) {
            if (frame.type == "wrong" || frame.type == "full") {
                val reason = if (frame.type == "wrong") "The host needs the latest AniLumos preview to accept this invite." else "This preview room is full."
                leave()
                ui = ui.copy(status = reason)
                return
            }
            if (frame.type == "welcome" && frame.anime > 0 && canonicalPartyEpisode(frame.episode).isNotEmpty()) {
                anime = frame.anime
                hostKey = event.pubkey
                destination = PartyDestination(anime, canonicalPartyEpisode(frame.episode))
                openPanel()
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

    private fun validHandshake(frame: PartyFrame, sender: String): Boolean {
        if (room?.legacy != false || frame.anime != 0 || frame.nonce.isBlank()) return false
        return if (ui.hosting) {
            frame.type == "hello" && frame.exchange.length in 80..180 && sender !in peers
        } else {
            isGuest && hostKey == null && roomKey == null && frame.recipient == publicKey &&
                frame.nonce == nonce && frame.type in setOf("pending", "welcome-key", "denied", "full")
        }
    }

    private fun refreshRequests() {
        val requests = pendingGuests.map { (id, guest) -> PartyJoinRequest(id, guest.name) }
        ui = ui.copy(requests = requests)
    }

    private fun exchangeContext(guest: String, host: String, requestNonce: String): String =
        "${room?.tag}:$guest:$host:$requestNonce"

    private fun sendApprovedKey(guestKey: String, request: PendingGuest) {
        val local = exchange ?: return
        val key = roomKey ?: return
        val envelope = PartyCrypto.wrap(local, request.exchange, exchangeContext(guestKey, publicKey, request.nonce), key) ?: return
        send(PartyFrame("welcome-key", 0, 0, 0, recipient = guestKey, nonce = request.nonce,
            exchange = PartyCrypto.publicExchange(local), wrapped = envelope), handshake = true)
    }

    internal fun approveJoin(guestKey: String) {
        if (!ui.hosting) return
        val request = pendingGuests.remove(guestKey) ?: return
        refreshRequests()
        if (peers.size + approvedGuests.size >= MAX_GUESTS) {
            send(PartyFrame("full", 0, 0, 0, recipient = guestKey, nonce = request.nonce), handshake = true)
            return
        }
        approvedGuests[guestKey] = request.copy(seenAt = elapsed())
        sendApprovedKey(guestKey, request)
    }

    internal fun denyJoin(guestKey: String) {
        val request = pendingGuests.remove(guestKey) ?: return
        refreshRequests()
        send(PartyFrame("denied", 0, 0, 0, recipient = guestKey, nonce = request.nonce), handshake = true)
    }

    private fun receiveHandshake(frame: PartyFrame, sender: String) {
        if (ui.hosting && frame.type == "hello") {
            val approved = approvedGuests[sender]
            if (approved != null && approved.nonce == frame.nonce && approved.exchange == frame.exchange) {
                sendApprovedKey(sender, approved)
                return
            }
            if (peers.size + approvedGuests.size >= MAX_GUESTS || pendingGuests.size >= 12 && sender !in pendingGuests) {
                send(PartyFrame("full", 0, 0, 0, recipient = sender, nonce = frame.nonce), handshake = true)
                return
            }
            pendingGuests[sender] = PendingGuest(frame.name.ifBlank { "Guest" }, frame.nonce, frame.exchange, elapsed())
            refreshRequests()
            send(PartyFrame("pending", 0, 0, 0, recipient = sender, nonce = frame.nonce), handshake = true)
            return
        }
        when (frame.type) {
            "pending" -> {
                waitingApproval = true
                ui = ui.copy(status = "Waiting for host approval…")
            }
            "denied", "full" -> {
                val reason = if (frame.type == "denied") "The host declined your request." else "This room is full."
                leave()
                ui = ui.copy(status = reason)
            }
            "welcome-key" -> {
                val local = exchange ?: return
                val key = PartyCrypto.unwrap(local, frame.exchange, exchangeContext(publicKey, sender, nonce), frame.wrapped) ?: return
                roomKey = key
                acceptedHostKey = sender
                lastPresenceAt = 0
                announce(force = true)
            }
        }
    }

    private fun acceptState(frame: PartyFrame) {
        if (canonicalPartyEpisode(frame.episode).isEmpty()) return
        val now = elapsed()
        val networkDelay = (System.currentTimeMillis() - frame.timestamp).coerceIn(0, 1_500)
        remote = Remote(frame, now - networkDelay)
        lastHostAt = now
        remoteEpisode = canonicalPartyEpisode(frame.episode)
        ui = ui.copy(hostReady = true, memberCount = frame.members, participants = frame.participants)
        follow()
    }

    private fun follow(force: Boolean = false) {
        if (!isGuest || !ui.hostReady) return
        val target = remote ?: return
        val b = binding
        if (b == null || b.animeId != anime) {
            ui = ui.copy(synced = false, status = "Opening host's anime…")
            return
        }
        val player = b.player
        if (b.episode != canonicalPartyEpisode(target.frame.episode)) {
            player.pause()
            ui = ui.copy(synced = false, status = "Opening host's episode…")
            return
        }
        if (player.currentMediaItem?.mediaId != b.mediaId || player.playbackState == Player.STATE_IDLE) {
            ui = ui.copy(synced = false, status = "Loading video…")
            return
        }
        val duration = player.duration
        if (duration != C.TIME_UNSET && duration > 0 && target.frame.duration > 0 &&
            abs(duration - target.frame.duration) > 20_000) {
            player.pause()
            ui = ui.copy(synced = false, status = "Different episode cut · try another source")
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
        val synced = player.playbackState == Player.STATE_READY && abs(player.currentPosition - position) <= 1_200
        ui = ui.copy(synced = synced, status = if (synced) "Synced" else "Syncing…")
    }

    fun resync() {
        if (ui.hosting) publishState(force = true) else follow(force = true)
    }

    fun chat(message: String): Boolean {
        val text = message.trim().take(MAX_CHAT)
        if (text.isBlank() || !ui.active || ui.relays == 0 || (!ui.hosting && !ui.hostReady)) return false
        if (send(PartyFrame("chat", anime, 0, 0, message = text))) {
            appendChat(UUID.randomUUID().toString(), nickname, text, true)
            return true
        } else {
            ui = ui.copy(status = "Message could not be sent · reconnecting")
            return false
        }
    }

    private fun appendChat(id: String, name: String, message: String, mine: Boolean) {
        if (message.isBlank()) return
        val line = PartyChat(id, name.ifBlank { "Guest" }, message, mine)
        ui = ui.copy(chat = (ui.chat + line).takeLast(100))
        _liveChat.tryEmit(line)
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
        roomKey?.fill(0)
        roomKey = null
        exchange = null
        acceptedHostKey = null
        waitingApproval = false
        pendingGuests.clear()
        approvedGuests.clear()
        quickComposerVisible = false
        hostKey = null
        publicKey = ""
        nonce = ""
        sequence = 0
        peers.clear()
        lastSequence.clear()
        remote = null
        remoteEpisode = null
        destination = null
        anime = 0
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
        canHost = false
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
