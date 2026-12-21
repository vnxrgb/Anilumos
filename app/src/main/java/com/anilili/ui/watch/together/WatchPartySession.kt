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
    val controlMode: String = "host",
    val controllerId: String = "",
    val controlRevision: Long = 0,
    val controlAction: String = "",
    val fromEpisode: String = "",
    val memberIds: List<String> = emptyList(),
    // Optional v2 additions. Older peers ignore these fields; null means unspecified.
    val avatar: String? = null,
    val memberAvatars: List<String> = emptyList(),
    val sourceProvider: String = "",
    val sourceVariant: String = "",
    val audioLanguage: String = "",
)

internal data class PartyJoinRequest(val id: String, val name: String, val avatar: String = "")
internal data class PartyChat(
    val id: String, val name: String, val message: String, val mine: Boolean,
    val activity: Boolean = false, val senderId: String = "", val avatar: String = "",
)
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
    val controlMode: String = "host",
    val controllerId: String = "",
    val controlRevision: Long = 0,
    val memberIds: List<String> = emptyList(),
    val memberAvatars: List<String> = emptyList(),
) {
    val active: Boolean get() = code.isNotEmpty()
}

internal fun partyMayControl(host: String, actor: String, mode: String, delegate: String): Boolean =
    actor.isNotEmpty() && (actor == host || mode == "everyone" || mode == "selected" && actor == delegate)

internal fun partyPlaybackTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
    else "$minutes:${(seconds % 60).toString().padStart(2, '0')}"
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
 * One room per app session, with a native anime player attached when available. All player and UI access is on the main dispatcher.
 * The relay transport only receives small encrypted frames; it never sees media URLs or video.
 */
class WatchPartySession(
    private var anime: Int,
    private val scope: CoroutineScope,
    initialFloatingComments: Boolean = true,
    initialDisplayName: String = "",
    private val saveDisplayName: (String) -> Unit = {},
    private val saveFloatingComments: (Boolean) -> Unit = {},
    initialAvatar: String = "",
    private val saveAvatar: (String) -> Unit = {},
) {
    private data class Binding(val player: Player, val animeId: Int, val episode: String, val mediaId: String, val source: PartySourceKey)
    private data class Peer(val name: String, val seenAt: Long, val avatar: String = "")
    private data class Remote(val frame: PartyFrame, val receivedAt: Long)
    private data class EpisodeBinding(val animeId: Int, val current: String, val numbers: List<String>, val select: (Int) -> Unit)
    private data class PendingGuest(val name: String, val nonce: String, val exchange: String, val seenAt: Long, val avatar: String = "")

    internal var ui by mutableStateOf(PartyUi())
        private set
    var remoteEpisode by mutableStateOf<String?>(null)
        private set
    internal var remoteSourceHint by mutableStateOf<PartySourceHint?>(null)
        private set
    internal var cutMismatch by mutableStateOf<PartyCutMismatch?>(null)
        private set
    internal var sourceSearchExhausted by mutableStateOf(false)
        private set
    internal var watchDifferentCut by mutableStateOf(false)
        private set
    internal var sourceRetry by mutableStateOf(0)
        private set

    internal fun finishSourceSearch() {
        if (!isGuest || cutMismatch == null || watchDifferentCut) return
        sourceSearchExhausted = true
        openPanel()
        follow()
    }
    internal fun retryMatchingSources() {
        if (!isGuest) return
        sourceSearchExhausted = false
        watchDifferentCut = false
        sourceRetry++
        follow()
    }
    internal fun allowDifferentCut() {
        if (!isGuest || cutMismatch == null || !sourceSearchExhausted) return
        watchDifferentCut = true
        follow(force = true)
    }
    private fun resetSourceMatch() {
        cutMismatch = null
        sourceSearchExhausted = false
        watchDifferentCut = false
        sourceRetry++
    }
    internal var destination by mutableStateOf<PartyDestination?>(null)
        private set
    internal var panelVisible by mutableStateOf(false)
        private set
    internal var canHost by mutableStateOf(false)
        private set
    internal var preferredName by mutableStateOf(initialDisplayName.trim().take(24))
        private set
    internal var preferredAvatar by mutableStateOf(validPartyAvatarReference(initialAvatar))
        private set
    internal fun updateProfile(name: String, avatar: String) {
        val chosenName = name.trim().take(24)
        val chosenAvatar = validPartyAvatarReference(avatar)
        if (chosenName == preferredName && chosenAvatar == preferredAvatar) return
        if (chosenName != preferredName) {
            preferredName = chosenName
            saveDisplayName(chosenName)
        }
        if (chosenAvatar != preferredAvatar) {
            preferredAvatar = chosenAvatar
            saveAvatar(chosenAvatar)
        }
        if (!isActive) return
        nickname = chosenName.ifEmpty { if (ui.hosting) "Host" else "Guest" }
        if (ui.hosting) {
            ui = ui.copy(participants = members(), memberIds = memberIds(), memberAvatars = memberAvatars())
            publishState(force = true)
        } else {
            val ownIndex = ui.memberIds.indexOf(publicKey)
            if (ownIndex >= 0) {
                ui = ui.copy(
                    participants = ui.participants.mapIndexed { i, value -> if (i == ownIndex) nickname else value },
                    memberAvatars = List(ui.participants.size) { i -> if (i == ownIndex) preferredAvatar else ui.memberAvatars.getOrNull(i).orEmpty() },
                )
            }
            announce(force = true)
        }
    }
    internal fun avatarForMember(id: String): String = if (id == publicKey) preferredAvatar else
        peers[id]?.avatar ?: ui.memberIds.indexOf(id).let { ui.memberAvatars.getOrNull(it).orEmpty() }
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
    internal val canControlPlayback: Boolean get() = !isActive || ui.hosting || ui.hostReady && partyMayControl(hostKey.orEmpty(), publicKey, ui.controlMode, ui.controllerId)
    internal val controlLabel: String get() = when (ui.controlMode) {
        "everyone" -> "Everyone can control"
        "selected" -> if (ui.controllerId == publicKey && isGuest) "You can control" else "${memberName(ui.controllerId)} can control"
        else -> if (ui.hosting) "You control playback" else "Host controls playback"
    }
    internal val controlMembers: List<Pair<String, String>> get() = if (ui.hosting) peers.map { it.key to it.value.name.ifBlank { "Guest" } } else emptyList()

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
    // A timed-out member may resume using the same signed identity; an explicit leave cannot.
    private val disconnectedPeers = linkedMapOf<String, Peer>()
    private var hostWasDisconnected = false
    private val lastSequence = mutableMapOf<String, Long>()
    private var binding: Binding? = null
    private var remote: Remote? = null
    private var lastHostAt = 0L
    private var lastSentAt = 0L
    private var lastPresenceAt = 0L
    private var lastSeekAt = 0L
    private var lastState: PartyFrame? = null
    private var episodeBinding: EpisodeBinding? = null
    private var lastHostEpisode: String? = null
    private var pendingEpisode: String? = null
    private var pendingEpisodeAt = 0L
    private val lastControlAt = mutableMapOf<String, Long>()
    private var speedCommandJob: Job? = null
    private var chosenRoomSpeed: Float? = null
    internal val roomPlaybackSpeed: Float? get() = chosenRoomSpeed.takeIf { ui.hosting && isActive }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (ui.hosting && ui.active && binding?.player === player) publishState(force = false)
        }
    }

    fun bind(player: Player, animeId: Int, episode: String, mediaId: String, provider: String = "", variant: String = ""): () -> Unit {
        binding?.player?.let { runCatching { it.removeListener(listener) } }
        val next = Binding(player, animeId, canonicalPartyEpisode(episode), mediaId, PartySourceKey(provider, variant))
        cutMismatch = null
        binding = next
        canHost = next.episode.isNotEmpty()
        if (ui.hosting && animeId == anime && next.episode.isNotEmpty() && next.episode != lastHostEpisode) {
            if (lastHostEpisode != null && pendingEpisode != next.episode) activity("$nickname moved to episode ${next.episode}")
            lastHostEpisode = next.episode
            pendingEpisode = null
        }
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

    internal fun bindEpisodeSelector(animeId: Int, current: String, episodes: List<String>, select: (Int) -> Unit): () -> Unit {
        val next = EpisodeBinding(animeId, canonicalPartyEpisode(current), episodes.map(::canonicalPartyEpisode), select)
        episodeBinding = next
        return { if (episodeBinding === next) episodeBinding = null }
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
        val chosenName = name.trim().take(24)
        if (chosenName != preferredName) {
            preferredName = chosenName
            saveDisplayName(chosenName)
        }
        nickname = chosenName.ifEmpty { if (hosting) "Host" else "Guest" }
        room = code
        secret = Secp256k1.secret()
        publicKey = Secp256k1.publicKey(checkNotNull(secret)).toHex()
        hostKey = publicKey.takeIf { hosting }
        nonce = UUID.randomUUID().toString()
        ui = PartyUi(code = code.pretty, hosting = hosting, status = "Connecting…", participants = listOf(nickname),
            memberIds = listOf(publicKey), memberAvatars = listOf(preferredAvatar))
        lastHostAt = elapsed()
        val joinedAt = lastHostAt
        if (hosting) { lastHostEpisode = binding?.episode; chosenRoomSpeed = binding?.player?.playbackParameters?.speed; openPanel() }

        val filter = buildJsonObject {
            put("kinds", buildJsonArray { add(JsonPrimitive(KIND)) })
            put("#t", buildJsonArray { add(JsonPrimitive(code.tag)) })
            put("since", System.currentTimeMillis() / 1000 - 30)
            put("limit", 0)
        }
        val connectedPool = RelayPool(WatchPartyRelays.urls, filter, client, scope)
        pool = connectedPool
        jobs += scope.launch {
            connectedPool.events.collect { incoming -> if (pool === connectedPool) receive(incoming.event) }
        }
        jobs += scope.launch {
            connectedPool.connected.collect { count ->
                if (pool !== connectedPool) return@collect
                val wasOffline = ui.relays == 0
                ui = ui.copy(relays = count)
                // A new relay gets the next normal heartbeat. Only a fully recovered
                // connection needs an immediate broadcast, not every newly opened socket.
                if (count > 0 && wasOffline) {
                    if (hosting) publishState(force = true) else announce(force = true)
                }
            }
        }
        jobs += scope.launch {
            while (pool === connectedPool) {
                if (ui.hosting) {
                    if (ui.relays > 0) {
                        val expired = peers.filterValues { elapsed() - it.seenAt > 45_000 }
                        expired.forEach { (id, peer) ->
                            peers.remove(id)
                            disconnectedPeers[id] = peer
                            activity("${peer.name.ifBlank { "Guest" }} disconnected")
                        }
                        while (disconnectedPeers.size > 32) disconnectedPeers.remove(disconnectedPeers.keys.first())
                    }
                    lastControlAt.keys.removeAll { it.substringBefore(':') !in peers }
                    if (ui.controlMode == "selected" && ui.controllerId !in peers) setControlMode("host")
                    val requestsChanged = pendingGuests.entries.removeAll { elapsed() - it.value.seenAt > 75_000 }
                    approvedGuests.entries.removeAll { elapsed() - it.value.seenAt > 75_000 }
                    if (requestsChanged) refreshRequests()
                    publishState(force = elapsed() - lastSentAt >= HEARTBEAT_MS)
                    ui = ui.copy(
                        memberCount = 1 + peers.size,
                        hostReady = ui.relays > 0,
                        participants = members(),
                        memberIds = memberIds(),
                        memberAvatars = memberAvatars(),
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
                        if (ui.hostReady) {
                            binding?.player?.pause()
                            if (hostKey != null && !hostWasDisconnected) {
                                hostWasDisconnected = true
                                appendActivity(UUID.randomUUID().toString(), "Host disconnected")
                            }
                        }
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
    private fun memberIds(): List<String> = listOf(publicKey) + peers.keys.toList()
    private fun memberAvatars(): List<String> = listOf(preferredAvatar) + peers.values.map { it.avatar }
    private fun memberName(id: String): String = if (id == publicKey) nickname else
        peers[id]?.name ?: ui.memberIds.indexOf(id).takeIf { it >= 0 }?.let { ui.participants.getOrNull(it) } ?: "Guest"

    internal fun setControlMode(mode: String, delegate: String = "") {
        if (!isActive || !ui.hosting || mode !in setOf("host", "selected", "everyone")) return
        val id = if (mode == "selected") delegate.takeIf { it in peers } ?: return else ""
        if (ui.controlMode == mode && ui.controllerId == id) return
        ui = ui.copy(controlMode = mode, controllerId = id, controlRevision = ui.controlRevision + 1)
        lastControlAt.clear()
        speedCommandJob?.cancel()
        send(PartyFrame("permissions", anime, 0, 0, controlMode = mode, controllerId = id, controlRevision = ui.controlRevision,
            participants = members(), memberIds = memberIds(), memberAvatars = memberAvatars(), members = peers.size + 1))
        publishState(force = true)
        activity(when (mode) {
            "everyone" -> "$nickname allowed everyone to control playback"
            "selected" -> "$nickname gave playback controls to ${memberName(id)}"
            else -> "$nickname reclaimed playback controls"
        })
    }

    private fun acceptPermissions(frame: PartyFrame) {
        if (frame.controlRevision < ui.controlRevision) return
        if (frame.controlRevision != ui.controlRevision) speedCommandJob?.cancel()
        ui = ui.copy(controlMode = frame.controlMode, controllerId = frame.controllerId, controlRevision = frame.controlRevision,
            memberIds = frame.memberIds, participants = frame.participants, memberCount = frame.members,
            memberAvatars = frame.participants.indices.map { index ->
                if (frame.memberIds.getOrNull(index) == publicKey) preferredAvatar
                else validPartyAvatarReference(frame.memberAvatars.getOrNull(index))
            })
    }

    private fun snapshot(): PartyFrame? {
        val b = binding ?: return null
        if (b.animeId != anime || b.episode.isEmpty() || b.player.currentMediaItem?.mediaId != b.mediaId) return null
        val p = b.player
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
        val audioLanguage = p.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.let { group -> (0 until group.length).firstOrNull { group.isTrackSelected(it) }?.let { group.getTrackFormat(it).language } }
            .orEmpty()
        val hint = partySourceHint(b.source.provider, b.source.variant, audioLanguage)
        return PartyFrame(
            type = "state", anime = anime, sequence = 0, timestamp = 0,
            episode = b.episode, position = p.currentPosition.coerceAtLeast(0),
            duration = duration, playing = p.playWhenReady && p.playbackState == Player.STATE_READY,
            speed = p.playbackParameters.speed.coerceIn(0.25f, 4f), members = peers.size + 1, participants = members(),
            memberIds = memberIds(), memberAvatars = memberAvatars(), controlMode = ui.controlMode, controllerId = ui.controllerId, controlRevision = ui.controlRevision,
            sourceProvider = hint?.key?.provider.orEmpty(), sourceVariant = hint?.key?.variant.orEmpty(), audioLanguage = hint?.audioLanguage.orEmpty(),
        )
    }

    private fun publishState(force: Boolean) {
        if (!ui.hosting || ui.relays == 0) return
        val snapshot = snapshot() ?: return
        val now = elapsed()
        val last = lastState
        val changed = last == null || last.episode != snapshot.episode ||
            last.duration != snapshot.duration || last.sourceProvider != snapshot.sourceProvider || last.sourceVariant != snapshot.sourceVariant || last.audioLanguage != snapshot.audioLanguage ||
            last.playing != snapshot.playing || last.speed != snapshot.speed || last.controlRevision != snapshot.controlRevision ||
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
            val payload = frame.copy(sequence = ++sequence, timestamp = System.currentTimeMillis(), name = nickname,
                avatar = preferredAvatar.takeIf { frame.type in setOf("hello", "here", "chat", "state", "welcome", "permissions") })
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
            (frame.avatar?.length ?: 0) > MAX_PARTY_AVATAR_REFERENCE || frame.memberAvatars.size > 8 ||
            frame.memberAvatars.any { it.length > MAX_PARTY_AVATAR_REFERENCE } ||
            frame.exchange.length > 180 || frame.wrapped.length > 256 || frame.nonce.length > 64 || frame.recipient.length > 64 ||
            frame.controlMode !in setOf("host", "selected", "everyone") || frame.controllerId.length > 64 || frame.controlRevision < 0 ||
            frame.controlAction.length > 20 || frame.fromEpisode.length > 24 || frame.memberIds.size > 8 || frame.memberIds.any { it.length != 64 } ||
            frame.position !in 0..86_400_000L || frame.duration !in 0..86_400_000L ||
            frame.speed !in 0.25f..4f || frame.members !in 1..8 || frame.participants.size > 8 || frame.participants.any { it.length > 24 }) return
        if (handshake && !validHandshake(frame, event.pubkey)) return
        // State, requests and presence are independently ordered. A later heartbeat must not
        // consume a playback request or activity arriving over a slower relay. Signed chat and
        // activity events are deduplicated by the relay pool rather than by state sequence.
        if (frame.type != "chat" && frame.type != "activity") {
            val stream = when (frame.type) {
                "state", "permissions" -> "authority"
                "control" -> "control"
                "welcome", "welcome-key", "full", "wrong", "pending", "denied" -> "welcome"
                else -> "presence"
            }
            val sequenceKey = "${event.pubkey}:$stream"
            if (frame.sequence <= (lastSequence[sequenceKey] ?: 0L)) return
            if (lastSequence.size >= 128 && sequenceKey !in lastSequence) return
            lastSequence[sequenceKey] = frame.sequence
        }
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
            val alreadyPresent = event.pubkey in peers
            val returning = disconnectedPeers.remove(event.pubkey) != null
            peers[event.pubkey] = Peer(frame.name, elapsed(), validPartyAvatarReference(frame.avatar))
            send(snap.copy(type = "welcome", recipient = event.pubkey, nonce = frame.nonce, members = peers.size + 1, participants = members(), memberIds = memberIds(), memberAvatars = memberAvatars()))
            if (!alreadyPresent) activity("${frame.name.ifBlank { "Guest" }} ${if (returning) "reconnected" else "joined the room"}")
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
            if (event.pubkey !in peers) {
                val disconnected = disconnectedPeers[event.pubkey] ?: return
                if (frame.type == "bye") {
                    disconnectedPeers.remove(event.pubkey)
                    activity("${disconnected.name.ifBlank { "Guest" }} left the room")
                    return
                }
                if (frame.type != "here" || peers.size >= MAX_GUESTS) return
                disconnectedPeers.remove(event.pubkey)
                peers[event.pubkey] = disconnected.copy(seenAt = elapsed())
                activity("${disconnected.name.ifBlank { "Guest" }} reconnected")
                publishState(force = true)
            }
            val previous = peers[event.pubkey]
            // Presence is ordered independently of chat and control. A delayed chat
            // must not overwrite a later profile edit.
            val avatar = if (frame.type == "here" && frame.avatar != null) validPartyAvatarReference(frame.avatar) else previous?.avatar.orEmpty()
            val name = if (frame.type == "here") frame.name else previous?.name ?: frame.name
            peers[event.pubkey] = Peer(name, elapsed(), avatar)
            if (frame.type == "here" && (previous?.name != name || previous?.avatar != avatar)) publishState(force = true)
        }
        when (frame.type) {
            "state" -> if (isGuest && event.pubkey == hostKey) acceptState(frame)
            "permissions" -> if (isGuest && event.pubkey == hostKey) acceptPermissions(frame)
            "control" -> if (ui.hosting && partyMayControl(publicKey, event.pubkey, ui.controlMode, ui.controllerId) &&
                frame.controlRevision == ui.controlRevision && frame.controlAction in setOf("play", "pause", "seek", "skip-intro", "skip-recap", "skip-outro", "speed", "episode")) {
                val now = elapsed()
                val rateKey = "${event.pubkey}:${frame.controlAction}"
                if (now - (lastControlAt[rateKey] ?: -10_000L) >= 120L) {
                    lastControlAt[rateKey] = now
                    applyControl(frame, memberName(event.pubkey))
                }
            }
            "activity" -> if (isGuest && event.pubkey == hostKey) appendActivity(event.id, frame.message)
            "here" -> Unit
            "chat" -> if (ui.hosting || hostKey != null) appendChat(
                event.id, frame.name, frame.message, false, event.pubkey,
                frame.avatar?.let(::validPartyAvatarReference) ?: avatarForMember(event.pubkey),
            )
            "bye" -> {
                if (ui.hosting) {
                    val leaving = peers.remove(event.pubkey)
                    disconnectedPeers.remove(event.pubkey)
                    leaving?.let { activity("${it.name.ifBlank { "Guest" }} left the room") }
                    lastControlAt.keys.removeAll { it.startsWith(event.pubkey + ":") }
                    if (ui.controlMode == "selected" && ui.controllerId == event.pubkey) setControlMode("host")
                }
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
        val requests = pendingGuests.map { (id, guest) -> PartyJoinRequest(id, guest.name, guest.avatar) }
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
            pendingGuests[sender] = PendingGuest(frame.name.ifBlank { "Guest" }, frame.nonce, frame.exchange, elapsed(), validPartyAvatarReference(frame.avatar))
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
        if (hostWasDisconnected) {
            hostWasDisconnected = false
            appendActivity(UUID.randomUUID().toString(), "Host reconnected")
        }
        val episode = canonicalPartyEpisode(frame.episode)
        val hint = partySourceHint(frame.sourceProvider, frame.sourceVariant, frame.audioLanguage)
        if (remoteEpisode != episode || remoteSourceHint?.key != hint?.key) resetSourceMatch()
        remoteEpisode = episode
        remoteSourceHint = hint
        acceptPermissions(frame)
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
        val differentCut = partyDurationsMismatch(duration, target.frame.duration)
        if (differentCut) {
            cutMismatch = PartyCutMismatch(b.source, duration, target.frame.duration)
            if (!watchDifferentCut) {
                player.pause()
                ui = ui.copy(synced = false, status = if (sourceSearchExhausted) "Different episode cut" else "Matching episode source…")
                return
            }
        } else if (duration > 0 && target.frame.duration > 0) {
            cutMismatch = null
            sourceSearchExhausted = false
            watchDifferentCut = false
        } else if (target.frame.duration > 0 && player.playbackState == Player.STATE_BUFFERING) {
            player.pause()
            ui = ui.copy(synced = false, status = "Checking episode duration…")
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
        ui = ui.copy(synced = synced && !differentCut, status = if (differentCut) "Different cut · timing may differ" else if (synced) "Synced" else "Syncing…")
    }

    internal var companionServer by mutableStateOf<TvCompanionServer?>(null)
        private set
    internal suspend fun startCompanion(): Boolean {
        if (!isActive) return false
        stopCompanion()
        val code = ui.code
        var opened: TvCompanionServer? = null
        try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { opened = TvCompanionServer.open() }
        } catch (failure: Exception) { opened?.close(); throw failure }
        val server = opened ?: return false
        if (ui.code != code) { server.close(); return false }
        companionServer = server
        server.start(scope, ::companionCommand) {
            if (companionServer === server) companionServer = null
        }
        return true
    }
    internal fun stopCompanion() {
        companionServer?.close()
        companionServer = null
    }

    private fun companionCommand(command: TvCompanionCommand): TvCompanionState {
        if (!isActive) return TvCompanionState(status = "Room ended", accepted = false)
        val player = binding?.player
        val allowed = canControlPlayback && player != null
        val accepted = when (command.action) {
            "status", "disconnect" -> true
            "play" -> allowed && requestPlay(true)
            "pause" -> allowed && requestPlay(false)
            "rewind", "forward" -> allowed && player != null && requestSeek(
                (player.currentPosition + if (command.action == "forward") 10_000 else -10_000)
                    .coerceIn(0L, player.duration.takeIf { it > 0L } ?: 86_400_000L))
            "chat" -> chat(command.value)
            "floating" -> { setFloatingComments(command.value == "true"); true }
            "resync" -> { resync(); true }
            "approve" -> ui.hosting && ui.requests.any { it.id == command.value }.also { if (it) approveJoin(command.value) }
            "deny" -> ui.hosting && ui.requests.any { it.id == command.value }.also { if (it) denyJoin(command.value) }
            "host", "everyone" -> ui.hosting.also { if (it) setControlMode(command.action) }
            "delegate" -> ui.hosting && controlMembers.any { it.first == command.value }.also { if (it) setControlMode("selected", command.value) }
            else -> false
        }
        return TvCompanionState(
            active = isActive, code = ui.code, status = ui.status, control = controlLabel,
            canControl = allowed, hosting = ui.hosting, playing = player?.playWhenReady == true,
            position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L, floating = floatingComments,
            members = ui.participants.take(8),
            chat = ui.chat.takeLast(12).map { "${it.name.take(24)}: ${it.message.take(240)}" },
            requests = ui.requests.take(8).map { TvCompanionPerson(it.id, it.name.take(24)) },
            delegates = controlMembers.take(8).map { TvCompanionPerson(it.first, it.second.take(24)) },
            accepted = accepted,
        )
    }

    internal fun requestPlay(playing: Boolean): Boolean = requestControl(if (playing) "play" else "pause")
    internal fun requestSeek(position: Long, action: String = "seek"): Boolean = requestControl(action, position = position)
    internal fun requestSpeed(speed: Float): Boolean {
        if (!isActive || !canControlPlayback || !speed.isFinite() || speed !in .25f..4f) return false
        val episode = binding?.episode ?: return false
        val revision = ui.controlRevision
        speedCommandJob?.cancel()
        // A speed slider emits intermediate steps; commit and log only the settled choice.
        speedCommandJob = scope.launch {
            delay(200)
            if (isActive && canControlPlayback && binding?.episode == episode && ui.controlRevision == revision) requestControl("speed", speed = speed)
        }
        return true
    }
    internal fun requestEpisode(episode: String): Boolean = requestControl("episode", episode = canonicalPartyEpisode(episode))

    private fun requestControl(action: String, position: Long = 0, speed: Float = 1f, episode: String = ""): Boolean {
        if (!isActive || !canControlPlayback) return false
        val b = binding ?: return false
        if (b.animeId != anime || b.episode.isEmpty()) return false
        if (isGuest && b.episode != remoteEpisode) return false
        val frame = PartyFrame("control", anime, 0, 0, position = position.coerceIn(0, 86_400_000),
            speed = speed, episode = episode, fromEpisode = b.episode, controlAction = action, controlRevision = ui.controlRevision)
        return if (ui.hosting) applyControl(frame, nickname) else send(frame)
    }

    /** The host is the only device that applies requested playback actions. Guests continue
     * following authoritative state; applying a received state never generates an activity entry. */
    private fun applyControl(frame: PartyFrame, actor: String): Boolean {
        if (!ui.hosting) return false
        val b = binding ?: return false
        if (b.animeId != anime || canonicalPartyEpisode(frame.fromEpisode) != b.episode ||
            b.player.currentMediaItem?.mediaId != b.mediaId) return false
        val player = b.player
        if (pendingEpisode != null && elapsed() - pendingEpisodeAt < 15_000L) return false
        val description = when (frame.controlAction) {
            "play" -> {
                if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) return false
                if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                player.play()
                "$actor resumed playback"
            }
            "pause" -> {
                if (!player.playWhenReady) return false
                player.pause()
                "$actor paused playback"
            }
            "seek", "skip-intro", "skip-recap", "skip-outro" -> {
                val duration = player.duration
                if (duration <= 0 || duration == C.TIME_UNSET || !player.isCurrentMediaItemSeekable) return false
                val target = frame.position.coerceIn(0, duration)
                if (abs(player.currentPosition - target) < 250L) return false
                player.seekTo(target)
                when (frame.controlAction) {
                    "skip-intro" -> "$actor skipped the intro"
                    "skip-recap" -> "$actor skipped the recap"
                    "skip-outro" -> "$actor skipped the outro"
                    else -> "$actor jumped to ${partyPlaybackTime(target)}"
                }
            }
            "speed" -> {
                val speed = frame.speed.takeIf { it.isFinite() && it in .25f..4f } ?: return false
                if (abs(player.playbackParameters.speed - speed) < .01f) return false
                player.setPlaybackSpeed(speed)
                chosenRoomSpeed = speed
                "$actor changed speed to ${speed}×"
            }
            "episode" -> {
                val selector = episodeBinding ?: return false
                val episode = canonicalPartyEpisode(frame.episode)
                if (selector.animeId != anime || selector.current != b.episode || episode.isEmpty() || episode == b.episode) return false
                val index = selector.numbers.indexOf(episode)
                if (index < 0) return false
                pendingEpisode = episode
                pendingEpisodeAt = elapsed()
                selector.select(index)
                "$actor selected episode $episode"
            }
            else -> return false
        }
        activity(description)
        publishState(force = true)
        return true
    }

    private fun activity(message: String) {
        if (!ui.hosting || !isActive) return
        appendActivity(UUID.randomUUID().toString(), message)
        send(PartyFrame("activity", anime, 0, 0, message = message))
    }

    private fun appendActivity(id: String, message: String) {
        if (message.isBlank() || ui.chat.any { it.id == id }) return
        // Deliberately never emit to liveChat: only actual user chat floats over video.
        ui = ui.copy(chat = (ui.chat + PartyChat(id, "", message, false, activity = true)).takeLast(100))
    }

    fun resync() {
        if (ui.hosting) publishState(force = true) else follow(force = true)
    }

    fun chat(message: String): Boolean {
        val text = message.trim().take(MAX_CHAT)
        if (text.isBlank() || !ui.active || ui.relays == 0 || (!ui.hosting && !ui.hostReady)) return false
        if (send(PartyFrame("chat", anime, 0, 0, message = text))) {
            appendChat(UUID.randomUUID().toString(), nickname, text, true, publicKey, preferredAvatar)
            return true
        } else {
            ui = ui.copy(status = "Message could not be sent · reconnecting")
            return false
        }
    }

    private fun appendChat(id: String, name: String, message: String, mine: Boolean, senderId: String, avatar: String) {
        if (message.isBlank()) return
        val line = PartyChat(id, name.ifBlank { "Guest" }, message, mine, senderId = senderId, avatar = validPartyAvatarReference(avatar))
        ui = ui.copy(chat = (ui.chat + line).takeLast(100))
        _liveChat.tryEmit(line)
    }

    fun leave() {
        stopCompanion()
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
        disconnectedPeers.clear()
        hostWasDisconnected = false
        lastSequence.clear()
        lastControlAt.clear()
        speedCommandJob?.cancel()
        speedCommandJob = null
        chosenRoomSpeed = null
        lastHostEpisode = null
        pendingEpisode = null
        pendingEpisodeAt = 0
        remote = null
        remoteEpisode = null
        remoteSourceHint = null
        resetSourceMatch()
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
        episodeBinding = null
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
        private val json = Json { ignoreUnknownKeys = true }
        private val client = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build()
    }
}
