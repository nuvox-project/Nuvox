package com.marco.nuvox.connect

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Servidor HTTP + SSE liviano (basado en java.net.ServerSocket, sin dependencias externas)
 * para Nuvox Connect: sirve la interfaz web móvil, autentica por token de sesión,
 * aplica permisos Host vs. Invitado y transmite estado + letra sincronizada en tiempo real.
 */
class ConnectWebServer(
    private val bridge: ConnectWebBridge,
    val auth: ConnectWebAuthManager = ConnectWebAuthManager(),
    private val preferredPort: Int = DEFAULT_PORT,
    private val htmlProvider: () -> String = { ConnectWebUi.renderHtml() }
) : Closeable {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class SseClient(
        val id: String,
        val socket: Socket,
        val out: BufferedOutputStream
    )

    private val sseClients = ConcurrentHashMap<String, SseClient>()

    private val _sessions = MutableStateFlow<List<ConnectClientSession>>(emptyList())
    val sessions: StateFlow<List<ConnectClientSession>> = _sessions.asStateFlow()

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptJob: Job? = null

    val isRunning: Boolean
        get() = serverSocket?.let { !it.isClosed } == true

    val boundPort: Int
        get() = serverSocket?.localPort ?: 0

    @Synchronized
    fun start(): Int {
        if (isRunning) return boundPort
        if (auth.token.isEmpty()) auth.regenerateToken()
        val socket = openServerSocket(preferredPort)
        serverSocket = socket
        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: IOException) {
                    if (socket.isClosed) break else continue
                }
                scope.launch { handleClient(client) }
            }
        }
        return socket.localPort
    }

    @Synchronized
    fun stop() {
        val srv = serverSocket
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        disconnectAllSse(revoked = true)
        auth.revokeAll()
        refreshSessions()
        runCatching { srv?.close() }
    }

    fun regenerateToken(): String {
        disconnectAllSse(revoked = true)
        val next = auth.regenerateToken()
        refreshSessions()
        return next
    }

    fun setAccessMode(mode: ConnectAccessMode) {
        auth.setAccessMode(mode)
        notifyStateChanged()
    }

    fun notifyStateChanged() {
        if (!isRunning || sseClients.isEmpty()) return
        val payload = encodeStatePayload()
        val frame = "event: state\ndata: $payload\n\n".toByteArray(Charsets.UTF_8)
        for ((id, client) in sseClients.entries.toList()) {
            try {
                synchronized(client.out) {
                    client.out.write(frame)
                    client.out.flush()
                }
                auth.touchSession(id)
            } catch (_: IOException) {
                sseClients.remove(id)
                auth.removeSession(id)
                runCatching { client.socket.close() }
                refreshSessions()
            }
        }
    }

    override fun close() {
        stop()
    }

    private fun openServerSocket(port: Int): ServerSocket {
        if (port in 1024..65535) {
            runCatching {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress("0.0.0.0", port), 32)
                }
            }
        }
        return ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress("0.0.0.0", 0), 32)
        }
    }

    private fun disconnectAllSse(revoked: Boolean) {
        val entries = sseClients.entries.toList()
        sseClients.clear()
        for ((id, client) in entries) {
            if (revoked) {
                runCatching {
                    synchronized(client.out) {
                        client.out.write("event: revoked\ndata: {\"reason\":\"revoked\"}\n\n".toByteArray(Charsets.UTF_8))
                        client.out.flush()
                    }
                }
            }
            runCatching { client.socket.close() }
            auth.removeSession(id)
        }
    }

    private fun refreshSessions() {
        _sessions.value = auth.activeSessions()
    }

    private fun encodeStatePayload(): String {
        val raw = bridge.snapshot().copy(
            mode = auth.accessMode.wireValue,
            timestampMs = System.currentTimeMillis()
        )
        return json.encodeToString(raw)
    }

    private suspend fun handleClient(socket: Socket) {
        var keepOpenForSse = false
        try {
            socket.soTimeout = 10_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val request = readHttpRequest(input) ?: return

            val method = request.method.uppercase()
            val path = request.path
            val token = extractToken(request)

            // CORS preflight for local network usage
            if (method == "OPTIONS") {
                writeResponse(socket, 204, "No Content", "text/plain; charset=utf-8", ByteArray(0))
                return
            }

            if (method == "GET" && (path == "/" || path == "/index.html")) {
                val html = htmlProvider().toByteArray(Charsets.UTF_8)
                writeResponse(socket, 200, "OK", "text/html; charset=utf-8", html)
                return
            }

            if (method == "GET" && path == "/api/health") {
                val body = json.encodeToString(ConnectApiResponse(ok = true)).toByteArray(Charsets.UTF_8)
                writeResponse(socket, 200, "OK", "application/json; charset=utf-8", body)
                return
            }

            // All /api/* endpoints require a valid session token
            if (!auth.isValidToken(token)) {
                writeJson(
                    socket,
                    401,
                    "Unauthorized",
                    ConnectApiResponse(
                        ok = false,
                        error = "unauthorized",
                        message = "Sesión expirada o revocada. Escaneá el código QR nuevamente."
                    )
                )
                return
            }

            when {
                method == "GET" && path == "/api/events" -> {
                    keepOpenForSse = true
                    handleSse(socket, request)
                }
                method == "GET" && path == "/api/state" -> {
                    val payload = encodeStatePayload().toByteArray(Charsets.UTF_8)
                    writeResponse(socket, 200, "OK", "application/json; charset=utf-8", payload)
                }
                method == "GET" && path == "/api/search" -> {
                    val query = request.queryParams["q"].orEmpty().trim()
                    if (!auth.isActionAllowed(ConnectWebAction.SEARCH)) {
                        writeForbidden(socket)
                        return
                    }
                    val results = if (query.isBlank()) emptyList() else runCatching { bridge.search(query) }.getOrDefault(emptyList())
                    val body = json.encodeToString(ConnectSearchResponse(query, results)).toByteArray(Charsets.UTF_8)
                    writeResponse(socket, 200, "OK", "application/json; charset=utf-8", body)
                }
                method == "POST" && path == "/api/control" -> {
                    handleControl(socket, request.body)
                }
                method == "POST" && path == "/api/queue/add" -> {
                    handleQueueAdd(socket, request.body)
                }
                method == "POST" && path == "/api/link" -> {
                    handleLinkImport(socket, request.body)
                }
                else -> {
                    writeJson(socket, 404, "Not Found", ConnectApiResponse(ok = false, error = "not_found"))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Drop malformed or abruptly closed client connections
        } finally {
            if (!keepOpenForSse) runCatching { socket.close() }
        }
    }

    private suspend fun handleSse(socket: Socket, request: HttpRequest) {
        val remoteIp = socket.inetAddress?.hostAddress.orEmpty()
        val userAgent = request.headers["user-agent"].orEmpty()
        val session = auth.registerSession(remoteIp, userAgent)
        val out = BufferedOutputStream(socket.getOutputStream())
        val sseClient = SseClient(session.id, socket, out)

        try {
            socket.soTimeout = 0
            val header = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/event-stream; charset=utf-8\r\n")
                append("Cache-Control: no-cache, no-transform\r\n")
                append("Connection: keep-alive\r\n")
                append("X-Accel-Buffering: no\r\n")
                append("\r\n")
            }
            synchronized(out) {
                out.write(header.toByteArray(Charsets.UTF_8))
                // Register before flushing initial state so no concurrent broadcast is missed
                sseClients[session.id] = sseClient
                writeSseEvent(out, "state", encodeStatePayload())
            }
            refreshSessions()

            // Keepalive loop until socket closes or server stops
            while (isRunning && !socket.isClosed && sseClients.containsKey(session.id)) {
                val closed = withTimeoutOrNull(15_000L) {
                    kotlinx.coroutines.delay(15_000L)
                    false
                }
                if (closed == null || !isRunning || socket.isClosed) break
                synchronized(out) {
                    out.write(": ping\n\n".toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        } catch (_: IOException) {
            // Client disconnected
        } finally {
            sseClients.remove(session.id)
            auth.removeSession(session.id)
            refreshSessions()
            runCatching { socket.close() }
        }
    }

    private suspend fun handleControl(socket: Socket, body: String) {
        val req = runCatching { json.decodeFromString<ConnectControlRequest>(body) }.getOrNull()
        if (req == null) {
            writeJson(socket, 400, "Bad Request", ConnectApiResponse(ok = false, error = "invalid_body"))
            return
        }
        val action = when (req.action.lowercase()) {
            "play" -> ConnectWebAction.PLAY
            "pause" -> ConnectWebAction.PAUSE
            "toggle" -> ConnectWebAction.TOGGLE_PLAY
            "next" -> ConnectWebAction.NEXT
            "previous", "prev" -> ConnectWebAction.PREVIOUS
            "seek" -> ConnectWebAction.SEEK
            "volume" -> ConnectWebAction.VOLUME
            "mute" -> ConnectWebAction.MUTE
            "shuffle" -> ConnectWebAction.SHUFFLE
            "repeat" -> ConnectWebAction.REPEAT
            "queue_play" -> ConnectWebAction.QUEUE_PLAY
            "queue_remove" -> ConnectWebAction.QUEUE_REMOVE
            "queue_move" -> ConnectWebAction.QUEUE_MOVE
            "queue_clear" -> ConnectWebAction.QUEUE_CLEAR
            else -> {
                writeJson(socket, 400, "Bad Request", ConnectApiResponse(ok = false, error = "unknown_action"))
                return
            }
        }
        if (!auth.isActionAllowed(action)) {
            writeForbidden(socket)
            return
        }

        when (action) {
            ConnectWebAction.PLAY -> bridge.play()
            ConnectWebAction.PAUSE -> bridge.pause()
            ConnectWebAction.TOGGLE_PLAY -> bridge.togglePlay()
            ConnectWebAction.NEXT -> bridge.next()
            ConnectWebAction.PREVIOUS -> bridge.previous()
            ConnectWebAction.SEEK -> bridge.seek((req.positionMs ?: 0L).coerceAtLeast(0L))
            ConnectWebAction.VOLUME -> bridge.setVolume((req.volume ?: 80).coerceIn(0, 100))
            ConnectWebAction.MUTE -> bridge.toggleMute()
            ConnectWebAction.SHUFFLE -> bridge.toggleShuffle()
            ConnectWebAction.REPEAT -> bridge.cycleRepeat()
            ConnectWebAction.QUEUE_PLAY -> req.index?.let { bridge.playQueueIndex(it) }
            ConnectWebAction.QUEUE_REMOVE -> req.index?.let { bridge.removeQueueIndex(it) }
            ConnectWebAction.QUEUE_MOVE -> {
                val from = req.from
                val to = req.to
                if (from != null && to != null) bridge.moveQueueItem(from, to)
            }
            ConnectWebAction.QUEUE_CLEAR -> bridge.clearQueue(req.keepCurrent ?: true)
            else -> Unit
        }
        notifyStateChanged()
        writeJson(socket, 200, "OK", ConnectApiResponse(ok = true))
    }

    private suspend fun handleQueueAdd(socket: Socket, body: String) {
        val req = runCatching { json.decodeFromString<ConnectQueueAddRequest>(body) }.getOrNull()
        if (req == null || req.id.isBlank() || req.title.isBlank()) {
            writeJson(socket, 400, "Bad Request", ConnectApiResponse(ok = false, error = "invalid_track"))
            return
        }
        val insertMode = ConnectQueueInsertMode.fromWire(req.mode)
        val requiredAction = when (insertMode) {
            ConnectQueueInsertMode.PLAY_NOW -> ConnectWebAction.PLAY_NOW
            ConnectQueueInsertMode.PLAY_NEXT -> ConnectWebAction.PLAY_NEXT
            ConnectQueueInsertMode.ENQUEUE -> ConnectWebAction.ENQUEUE
        }
        if (!auth.isActionAllowed(requiredAction)) {
            writeForbidden(socket)
            return
        }
        val item = ConnectSearchItem(
            id = req.id.trim(),
            title = req.title.trim().take(160),
            artist = req.artist.trim().take(120),
            artwork = req.artwork.trim().take(512),
            durationSec = req.durationSec.coerceAtLeast(0)
        )
        val added = bridge.addTrack(item, insertMode)
        notifyStateChanged()
        writeJson(
            socket,
            if (added) 200 else 500,
            if (added) "OK" else "Internal Server Error",
            ConnectApiResponse(
                ok = added,
                message = when {
                    !added -> "No se pudo agregar la canción."
                    insertMode == ConnectQueueInsertMode.PLAY_NOW -> "Reproduciendo ahora"
                    insertMode == ConnectQueueInsertMode.PLAY_NEXT -> "Agregada a continuación"
                    else -> "Agregada a la cola"
                }
            )
        )
    }

    private suspend fun handleLinkImport(socket: Socket, body: String) {
        val req = runCatching { json.decodeFromString<ConnectLinkImportRequest>(body) }.getOrNull()
        if (req == null || req.url.isBlank()) {
            writeJson(socket, 400, "Bad Request", ConnectApiResponse(ok = false, error = "invalid_url"))
            return
        }
        if (!auth.isActionAllowed(ConnectWebAction.IMPORT_LINK)) {
            writeForbidden(socket)
            return
        }
        val requestedMode = ConnectQueueInsertMode.fromWire(req.mode)
        // En Modo Invitado/Fiesta, los links siempre se encolan al final sin interrumpir lo que suena.
        val effectiveMode = if (auth.accessMode == ConnectAccessMode.GUEST_PARTY) {
            ConnectQueueInsertMode.ENQUEUE
        } else {
            requestedMode
        }
        val result = runCatching { bridge.importLink(req.url.trim(), effectiveMode) }
            .getOrElse { e ->
                ConnectLinkImportResponse(
                    ok = false,
                    message = e.message ?: "No se pudo importar el enlace."
                )
            }
        notifyStateChanged()
        val payload = json.encodeToString(result).toByteArray(Charsets.UTF_8)
        writeResponse(
            socket,
            if (result.ok) 200 else 422,
            if (result.ok) "OK" else "Unprocessable Entity",
            "application/json; charset=utf-8",
            payload
        )
    }

    private fun writeSseEvent(out: BufferedOutputStream, event: String, data: String) {
        val frame = "event: $event\ndata: $data\n\n"
        out.write(frame.toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun writeForbidden(socket: Socket) {
        writeJson(
            socket,
            403,
            "Forbidden",
            ConnectApiResponse(
                ok = false,
                error = "guest_mode_restricted",
                message = "Modo Invitado activo: solo podés buscar canciones o pegar links para agregar a la cola."
            )
        )
    }

    private inline fun <reified T> writeJson(socket: Socket, code: Int, reason: String, value: T) {
        val bytes = json.encodeToString(value).toByteArray(Charsets.UTF_8)
        writeResponse(socket, code, reason, "application/json; charset=utf-8", bytes)
    }

    private fun writeResponse(
        socket: Socket,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray
    ) {
        val out = BufferedOutputStream(socket.getOutputStream())
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun extractToken(request: HttpRequest): String? {
        request.queryParams["t"]?.takeIf(String::isNotBlank)?.let { return it }
        request.headers["x-connect-token"]?.takeIf(String::isNotBlank)?.let { return it }
        val authHeader = request.headers["authorization"]?.trim().orEmpty()
        if (authHeader.startsWith("Bearer ", ignoreCase = true)) {
            return authHeader.substring(7).trim().takeIf(String::isNotBlank)
        }
        return null
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var prev1 = 0
        var prev2 = 0
        var prev3 = 0
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val method = parts[0]
        val rawTarget = parts[1]
        val qIndex = rawTarget.indexOf('?')
        val path = if (qIndex >= 0) rawTarget.substring(0, qIndex) else rawTarget
        val query = if (qIndex >= 0) parseQuery(rawTarget.substring(qIndex + 1)) else emptyMap()

        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = input.read(buf, read, contentLength - read)
                if (n <= 0) break
                read += n
            }
            String(buf, 0, read, Charsets.UTF_8)
        } else {
            ""
        }
        return HttpRequest(method, path, query, headers, body)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isBlank()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val value = if (eq >= 0) pair.substring(eq + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, Charsets.UTF_8.name()) }.getOrDefault(key)
            val decodedVal = runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)
            map[decodedKey] = decodedVal
        }
        return map
    }

    companion object {
        const val DEFAULT_PORT = 48291
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 64 * 1024
    }
}
