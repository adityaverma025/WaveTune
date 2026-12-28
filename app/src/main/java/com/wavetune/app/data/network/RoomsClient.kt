package com.wavetune.app.data.network

import com.wavetune.app.data.model.RoomMember
import com.wavetune.app.data.model.RoomState
import com.wavetune.app.data.model.Track
import com.wavetune.app.data.store.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

enum class RoomMode(val label: String) {
    LAN_HOST("Same Wi-Fi • Free live sync"),
    LAN_GUEST("Connected over Wi-Fi"),
    SUPABASE("Internet sync (Supabase)"),
}

@Serializable
private data class WirePacket(
    val type: String, // "join" | "cmd" | "state" | "ping" | "leave" | "error"
    val userId: String = "",
    val name: String = "",
    val action: String = "", // "play" | "pause" | "seek" | "track" | "queue_add" | "host_only"
    val track: Track? = null,
    val queue: List<Track> = emptyList(),
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val hostOnly: Boolean = false,
    val state: RoomState? = null,
    val serverTimeMs: Long = 0L,
    val message: String? = null,
)

/**
 * Free ($0) real-time Listen-Together Rooms engine:
 * 1. **Zero-setup Same Wi-Fi / Hotspot LAN host** (default, $0, no account/server):
 *    Host runs a lightweight newline-JSON TCP hub on port 47831 and shares a 7-char
 *    Crockford Base32 room code (encoding the host's IPv4 directly — also accepts raw IP[:port]).
 * 2. **Supabase Free Tier (`0002-rooms.sql`)**: when URL + anon key are set in Settings,
 *    works across the internet anywhere.
 *
 * Syncs current track, play/pause, seek position (with drift compensation), queue,
 * host-only toggle, and member presence. Local files on the device are blocked from syncing.
 */
class RoomsClient(private val store: AppStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    val myId: String = UUID.randomUUID().toString()

    private val _room = MutableStateFlow<RoomState?>(null)
    val room: StateFlow<RoomState?> = _room.asStateFlow()

    private val _mode = MutableStateFlow<RoomMode?>(null)
    val mode: StateFlow<RoomMode?> = _mode.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _hostAddress = MutableStateFlow<String?>(null)
    val hostAddress: StateFlow<String?> = _hostAddress.asStateFlow()

    private val _isHost = MutableStateFlow(false)
    val isHost: StateFlow<Boolean> = _isHost.asStateFlow()

    /** Hooked by PlayerController so remote state updates drive ExoPlayer cleanly. */
    var onRemoteState: ((RoomState, Long) -> Unit)? = null
    var onRoomEntered: (() -> Unit)? = null
    var onRoomLeft: (() -> Unit)? = null

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var clientSocket: Socket? = null
    private var clientWriter: BufferedWriter? = null
    private var clientJob: Job? = null
    private var pollJob: Job? = null
    private var pingJob: Job? = null

    private class ClientConn(
        val userId: String,
        val name: String,
        val socket: Socket,
        val writer: BufferedWriter,
    )

    private val clients = CopyOnWriteArrayList<ClientConn>()

    fun inRoom(): Boolean = _room.value != null

    fun canControl(): Boolean {
        val r = _room.value ?: return true
        return !r.hostOnly || _isHost.value
    }

    fun startRoom(
        hostOnly: Boolean,
        currentTrack: Track?,
        queue: List<Track>,
        positionMs: Long,
        isPlaying: Boolean,
    ) {
        leaveRoom(silent = true)
        val name = store.settings.value.displayName.ifBlank { "Host" }
        val server = store.settings.value.roomsServerUrl.trim()
        val key = store.settings.value.roomsAnonKey.trim()

        val safeTrack = currentTrack?.takeUnless { it.isLocal || !it.localUri.isNullOrBlank() }
        val safeQueue = queue.filterNot { it.isLocal || !it.localUri.isNullOrBlank() }

        if (server.isNotEmpty() && key.isNotEmpty()) {
            scope.launch {
                val res = callRpc(server, key, "create_room", buildJsonObject {
                    put("p_host_only", hostOnly)
                }.toString())
                if (res != null) {
                    val code = runCatching {
                        json.decodeFromString<RoomState>(res).code
                    }.getOrElse { randomFallbackCode() }
                    val state = RoomState(
                        id = UUID.randomUUID().toString(),
                        code = code,
                        hostOnly = hostOnly,
                        isPlaying = safeTrack != null && isPlaying,
                        positionMs = if (safeTrack != null) positionMs else 0L,
                        updatedAtMs = System.currentTimeMillis(),
                        currentTrack = safeTrack,
                        queue = safeQueue,
                        members = listOf(RoomMember(myId, name, isHost = true)),
                    )
                    _isHost.value = true
                    _mode.value = RoomMode.SUPABASE
                    _room.value = state
                    _status.value = "Share this code with friends anywhere"
                    onRoomEntered?.invoke()
                    startSupabasePolling(server, key, code)
                    return@launch
                } else {
                    _status.value = "Supabase unreachable — starting free Wi-Fi room instead"
                    startLanHost(name, hostOnly, safeTrack, safeQueue, positionMs, isPlaying)
                }
            }
        } else {
            scope.launch {
                startLanHost(name, hostOnly, safeTrack, safeQueue, positionMs, isPlaying)
            }
        }
    }

    private suspend fun startLanHost(
        hostName: String,
        hostOnly: Boolean,
        safeTrack: Track?,
        safeQueue: List<Track>,
        positionMs: Long,
        isPlaying: Boolean,
    ) {
        val sock = runCatching { ServerSocket(DEFAULT_PORT) }
            .getOrElse { runCatching { ServerSocket(0) }.getOrNull() }
        if (sock == null) {
            _status.value = "Couldn't open local room port. Check Wi-Fi connection."
            return
        }
        serverSocket = sock
        val ip = localLanIpv4()
        val port = sock.localPort
        val code = if (ip != null && port == DEFAULT_PORT) {
            encodeIpv4ToCode(ip)
        } else if (ip != null) {
            "$ip:$port"
        } else {
            randomFallbackCode()
        }

        _hostAddress.value = ip?.let { "$it:$port" }
        _isHost.value = true
        _mode.value = RoomMode.LAN_HOST
        val initial = RoomState(
            id = UUID.randomUUID().toString(),
            code = code,
            hostOnly = hostOnly,
            isPlaying = safeTrack != null && isPlaying,
            positionMs = if (safeTrack != null) positionMs else 0L,
            updatedAtMs = System.currentTimeMillis(),
            currentTrack = safeTrack,
            queue = safeQueue,
            members = listOf(RoomMember(myId, hostName, isHost = true)),
        )
        _room.value = initial
        _status.value = if (ip != null) {
            "Friends on your Wi-Fi or hotspot can join with code $code ($ip)"
        } else {
            "Connect to Wi-Fi or turn on hotspot so friends can join"
        }
        onRoomEntered?.invoke()

        acceptJob = scope.launch {
            while (isActive && !sock.isClosed) {
                val client = runCatching { sock.accept() }.getOrNull() ?: break
                launch { handleLanClient(client) }
            }
        }
        pingJob = scope.launch {
            while (isActive && serverSocket != null && !sock.isClosed) {
                delay(4000L)
                broadcastState()
            }
        }
    }

    private suspend fun handleLanClient(socket: Socket) = withContext(Dispatchers.IO) {
        var conn: ClientConn? = null
        try {
            socket.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            while (true) {
                val line = reader.readLine() ?: break
                val pkt = runCatching { json.decodeFromString<WirePacket>(line) }.getOrNull() ?: continue
                when (pkt.type) {
                    "join" -> {
                        val uid = pkt.userId.ifBlank { UUID.randomUUID().toString() }
                        val memberName = pkt.name.ifBlank { "Guest" }
                        conn = ClientConn(uid, memberName, socket, writer)
                        clients.removeAll { it.userId == uid }
                        clients.add(conn)
                        val cur = _room.value
                        if (cur != null) {
                            val nextMembers = (cur.members.filterNot { it.userId == uid } + RoomMember(uid, memberName, isHost = false))
                            _room.value = cur.copy(members = nextMembers, updatedAtMs = System.currentTimeMillis())
                            broadcastState()
                        }
                    }
                    "cmd" -> {
                        val cur = _room.value ?: continue
                        val senderId = conn?.userId ?: pkt.userId
                        if (cur.hostOnly && senderId != myId) {
                            sendPacket(writer, WirePacket(type = "error", message = "Host controls music in this room"))
                            continue
                        }
                        applyCommandAsHost(pkt, fromRemote = true)
                    }
                    "leave" -> break
                }
            }
        } catch (_: Throwable) {
        } finally {
            conn?.let { c ->
                clients.remove(c)
                _room.value?.let { cur ->
                    _room.value = cur.copy(members = cur.members.filterNot { it.userId == c.userId })
                    broadcastState()
                }
            }
            runCatching { socket.close() }
        }
    }

    fun joinRoom(rawCode: String) {
        val clean = rawCode.trim()
        if (clean.length < 4) {
            _status.value = "Enter a valid room code"
            return
        }
        leaveRoom(silent = true)

        val server = store.settings.value.roomsServerUrl.trim()
        val key = store.settings.value.roomsAnonKey.trim()
        val myName = store.settings.value.displayName.ifBlank { "Guest" }

        // Check if input is a LAN code or IP[:port] first
        val targetLan = decodeCodeOrIp(clean)
        if (targetLan != null) {
            scope.launch {
                connectLanGuest(targetLan.first, targetLan.second, clean.uppercase(), myName)
            }
            return
        }

        if (server.isNotEmpty() && key.isNotEmpty()) {
            scope.launch {
                val res = callRpc(server, key, "join_room", buildJsonObject { put("p_code", clean.uppercase()) }.toString())
                if (res != null) {
                    _isHost.value = false
                    _mode.value = RoomMode.SUPABASE
                    runCatching { json.decodeFromString<RoomState>(res) }.getOrNull()?.let { st ->
                        _room.value = st
                        onRoomEntered?.invoke()
                        onRemoteState?.invoke(st, System.currentTimeMillis())
                    }
                    _status.value = "Joined ${clean.uppercase()}"
                    startSupabasePolling(server, key, clean.uppercase())
                } else {
                    _status.value = "Room ${clean.uppercase()} not found"
                }
            }
        } else {
            _status.value = "Invalid room code. On Wi-Fi, ask the host for their 7-character code or IP address."
        }
    }

    private suspend fun connectLanGuest(hostIp: String, port: Int, code: String, myName: String) {
        _status.value = "Joining $code…"
        val sock = runCatching {
            Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress(hostIp, port), 4500)
            }
        }.getOrNull()

        if (sock == null) {
            _status.value = "Couldn't reach room $code ($hostIp). Make sure both phones are on the same Wi-Fi or hotspot."
            return
        }
        clientSocket = sock
        val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
        clientWriter = writer
        _isHost.value = false
        _mode.value = RoomMode.LAN_GUEST
        _hostAddress.value = "$hostIp:$port"
        _status.value = "Connected to $hostIp"

        sendPacket(writer, WirePacket(type = "join", userId = myId, name = myName))

        var entered = false
        clientJob = scope.launch {
            try {
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                while (isActive && !sock.isClosed) {
                    val line = reader.readLine() ?: break
                    val pkt = runCatching { json.decodeFromString<WirePacket>(line) }.getOrNull() ?: continue
                    when (pkt.type) {
                        "state" -> {
                            val st = pkt.state ?: continue
                            _room.value = st
                            if (!entered) {
                                entered = true
                                onRoomEntered?.invoke()
                            }
                            onRemoteState?.invoke(st, if (pkt.serverTimeMs > 0L) pkt.serverTimeMs else System.currentTimeMillis())
                        }
                        "error" -> pkt.message?.let { _status.value = it }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                if (_mode.value == RoomMode.LAN_GUEST) {
                    _status.value = "Host ended the room"
                    leaveRoom(silent = false)
                }
            }
        }
    }

    fun leaveRoom(silent: Boolean = false) {
        val wasInRoom = _room.value != null
        acceptJob?.cancel(); acceptJob = null
        pingJob?.cancel(); pingJob = null
        pollJob?.cancel(); pollJob = null
        clientJob?.cancel(); clientJob = null

        val cw = clientWriter
        if (cw != null) {
            scope.launch { runCatching { sendPacket(cw, WirePacket(type = "leave", userId = myId)) } }
        }
        runCatching { clientSocket?.close() }
        clientSocket = null; clientWriter = null

        clients.forEach { runCatching { it.socket.close() } }
        clients.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null

        _room.value = null
        _mode.value = null
        _hostAddress.value = null
        _isHost.value = false
        if (!silent) _status.value = null
        if (wasInRoom) onRoomLeft?.invoke()
    }

    /* -------- Playback sync hooks called by PlayerController -------- */

    fun publishTrack(track: Track, queue: List<Track>, positionMs: Long = 0L, isPlaying: Boolean = true) {
        if (!inRoom()) return
        if (track.isLocal || !track.localUri.isNullOrBlank()) return
        val safeQ = queue.filterNot { it.isLocal || !it.localUri.isNullOrBlank() }
        val pkt = WirePacket(type = "cmd", userId = myId, action = "track", track = track, queue = safeQ, positionMs = positionMs, isPlaying = isPlaying)
        dispatchCommand(pkt)
    }

    fun publishPlayPause(isPlaying: Boolean, positionMs: Long) {
        if (!inRoom()) return
        val pkt = WirePacket(type = "cmd", userId = myId, action = if (isPlaying) "play" else "pause", positionMs = positionMs, isPlaying = isPlaying)
        dispatchCommand(pkt)
    }

    fun publishSeek(positionMs: Long, isPlaying: Boolean) {
        if (!inRoom()) return
        val pkt = WirePacket(type = "cmd", userId = myId, action = "seek", positionMs = positionMs, isPlaying = isPlaying)
        dispatchCommand(pkt)
    }

    fun publishQueueAdd(track: Track) {
        if (!inRoom() || track.isLocal || !track.localUri.isNullOrBlank()) return
        dispatchCommand(WirePacket(type = "cmd", userId = myId, action = "queue_add", track = track))
    }

    fun setHostOnly(hostOnly: Boolean) {
        if (!inRoom() || !_isHost.value) return
        dispatchCommand(WirePacket(type = "cmd", userId = myId, action = "host_only", hostOnly = hostOnly))
    }

    private fun dispatchCommand(pkt: WirePacket) {
        val curMode = _mode.value ?: return
        if (!canControl() && pkt.action != "queue_add") return
        when (curMode) {
            RoomMode.LAN_HOST -> applyCommandAsHost(pkt, fromRemote = false)
            RoomMode.LAN_GUEST -> {
                val w = clientWriter ?: return
                scope.launch { sendPacket(w, pkt) }
            }
            RoomMode.SUPABASE -> {
                applyCommandAsHost(pkt, fromRemote = false)
                val server = store.settings.value.roomsServerUrl.trim()
                val key = store.settings.value.roomsAnonKey.trim()
                val st = _room.value ?: return
                if (server.isNotEmpty() && key.isNotEmpty()) {
                    scope.launch {
                        callRpc(server, key, "update_room_state", buildJsonObject {
                            put("p_code", st.code)
                            put("p_state", json.encodeToString(st))
                        }.toString())
                    }
                }
            }
        }
    }

    private fun applyCommandAsHost(pkt: WirePacket, fromRemote: Boolean) {
        val cur = _room.value ?: return
        val now = System.currentTimeMillis()
        val updated = when (pkt.action) {
            "track" -> {
                val t = pkt.track ?: return
                if (t.isLocal || !t.localUri.isNullOrBlank()) return
                val nextQ = pkt.queue.takeIf { it.isNotEmpty() } ?: (cur.queue + t).distinctBy { it.id }
                cur.copy(currentTrack = t, queue = nextQ, positionMs = pkt.positionMs, isPlaying = pkt.isPlaying, updatedAtMs = now)
            }
            "play" -> cur.copy(isPlaying = true, positionMs = pkt.positionMs, updatedAtMs = now)
            "pause" -> cur.copy(isPlaying = false, positionMs = pkt.positionMs, updatedAtMs = now)
            "seek" -> cur.copy(positionMs = pkt.positionMs, isPlaying = pkt.isPlaying, updatedAtMs = now)
            "queue_add" -> {
                val t = pkt.track ?: return
                val nextQ = if (cur.queue.any { it.id == t.id }) cur.queue else cur.queue + t
                cur.copy(queue = nextQ, updatedAtMs = now)
            }
            "host_only" -> cur.copy(hostOnly = pkt.hostOnly, updatedAtMs = now)
            else -> return
        }
        _room.value = updated
        if (fromRemote) onRemoteState?.invoke(updated, now)
        broadcastState()
    }

    private fun broadcastState() {
        val st = _room.value ?: return
        if (_mode.value != RoomMode.LAN_HOST) return
        val payload = WirePacket(type = "state", state = st, serverTimeMs = System.currentTimeMillis())
        scope.launch {
            clients.forEach { c ->
                val ok = sendPacket(c.writer, payload)
                if (!ok) {
                    clients.remove(c)
                    runCatching { c.socket.close() }
                }
            }
        }
    }

    private fun sendPacket(writer: BufferedWriter, packet: WirePacket): Boolean = runCatching {
        synchronized(writer) {
            writer.write(json.encodeToString(packet))
            writer.write("\n")
            writer.flush()
        }
        true
    }.getOrDefault(false)

    private fun startSupabasePolling(server: String, key: String, code: String) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val res = callRpc(server, key, "room_ping", buildJsonObject { put("p_code", code) }.toString())
                res?.let { raw ->
                    runCatching { json.decodeFromString<RoomState>(raw) }.getOrNull()?.let { st ->
                        val prev = _room.value
                        _room.value = st
                        if (prev == null || st.updatedAtMs > prev.updatedAtMs) {
                            onRemoteState?.invoke(st, System.currentTimeMillis())
                        }
                    }
                }
                delay(2500L)
            }
        }
    }

    private suspend fun callRpc(server: String, anonKey: String, fn: String, body: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${server.trimEnd('/')}/rest/v1/rpc/$fn")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $anonKey")
                    .post(body.toRequestBody(JSON_MEDIA))
                    .build()
                HttpClients.shared.newCall(req).execute().use { res ->
                    if (res.isSuccessful) res.body.string() else null
                }
            }.getOrNull()
        }

    companion object {
        const val DEFAULT_PORT = 47831
        private const val B32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

        private fun randomFallbackCode(): String = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")

        private fun localLanIpv4(): String? = runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<String>()
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                            candidates += ip
                        }
                    }
                }
            }
            candidates.firstOrNull()
        }.getOrNull()

        /** Encodes an IPv4 address into a compact 7-char Crockford Base32 room code (case-insensitive, no I/L/O/U). */
        fun encodeIpv4ToCode(ip: String): String {
            val parts = ip.split(".").mapNotNull { it.toLongOrNull() }
            if (parts.size != 4) return randomFallbackCode()
            var value = (parts[0] shl 24) or (parts[1] shl 16) or (parts[2] shl 8) or parts[3]
            val chars = CharArray(7)
            for (i in 6 downTo 0) {
                chars[i] = B32[(value and 31L).toInt()]
                value = value ushr 5
            }
            return String(chars)
        }

        private fun decodeCodeOrIp(input: String): Pair<String, Int>? {
            val trimmed = input.trim()
            // Raw IPv4 or IPv4:port
            val ipRegex = Regex("^(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})(?::(\\d{1,5}))?$")
            ipRegex.matchEntire(trimmed)?.let { m ->
                val ip = m.groupValues[1]
                val port = m.groupValues[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: DEFAULT_PORT
                return ip to port
            }
            // 7-char Crockford Base32 room code
            val norm = trimmed.uppercase().replace("O", "0").replace("I", "1").replace("L", "1").replace("-", "")
            if (norm.length == 7 && norm.all { it in B32 }) {
                var value = 0L
                for (ch in norm) {
                    value = (value shl 5) or B32.indexOf(ch).toLong()
                }
                if (value in 0L..0xFFFFFFFFL) {
                    val a = (value ushr 24) and 255
                    val b = (value ushr 16) and 255
                    val c = (value ushr 8) and 255
                    val d = value and 255
                    if (a == 192L || a == 10L || a == 172L) {
                        return "$a.$b.$c.$d" to DEFAULT_PORT
                    }
                }
            }
            return null
        }
    }
}
