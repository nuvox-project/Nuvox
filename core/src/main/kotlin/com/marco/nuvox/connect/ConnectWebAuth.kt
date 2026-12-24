package com.marco.nuvox.connect

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

enum class ConnectAccessMode(val wireValue: String, val label: String) {
    FULL_CONTROL("FULL_CONTROL", "Control total (Host)"),
    GUEST_PARTY("GUEST_PARTY", "Modo Invitado / Fiesta");

    companion object {
        fun fromWire(value: String?): ConnectAccessMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: FULL_CONTROL
    }
}

enum class ConnectWebAction {
    PLAY,
    PAUSE,
    TOGGLE_PLAY,
    NEXT,
    PREVIOUS,
    SEEK,
    VOLUME,
    MUTE,
    SHUFFLE,
    REPEAT,
    QUEUE_PLAY,
    QUEUE_REMOVE,
    QUEUE_MOVE,
    QUEUE_CLEAR,
    SEARCH,
    ENQUEUE,
    PLAY_NEXT,
    PLAY_NOW,
    IMPORT_LINK
}

data class ConnectClientSession(
    val id: String,
    val deviceName: String,
    val remoteIp: String,
    val connectedAtMs: Long,
    val lastSeenMs: Long
)

class ConnectWebAuthManager(
    initialMode: ConnectAccessMode = ConnectAccessMode.FULL_CONTROL
) {
    private val random = SecureRandom()
    private val currentToken = AtomicReference(generateToken())
    private val currentMode = AtomicReference(initialMode)
    private val sessions = ConcurrentHashMap<String, ConnectClientSession>()

    val token: String get() = currentToken.get()
    val accessMode: ConnectAccessMode get() = currentMode.get()

    fun setAccessMode(mode: ConnectAccessMode) {
        currentMode.set(mode)
    }

    fun regenerateToken(): String {
        val next = generateToken()
        currentToken.set(next)
        sessions.clear()
        return next
    }

    fun revokeAll() {
        currentToken.set("")
        sessions.clear()
    }

    fun isValidToken(candidate: String?): Boolean {
        val expected = currentToken.get()
        if (expected.isEmpty() || candidate.isNullOrBlank()) return false
        val a = candidate.trim().toByteArray(Charsets.UTF_8)
        val b = expected.toByteArray(Charsets.UTF_8)
        return a.size == b.size && MessageDigest.isEqual(a, b)
    }

    fun isActionAllowed(action: ConnectWebAction, mode: ConnectAccessMode = accessMode): Boolean {
        return when (mode) {
            ConnectAccessMode.FULL_CONTROL -> true
            ConnectAccessMode.GUEST_PARTY -> action in GUEST_ALLOWED_ACTIONS
        }
    }

    fun registerSession(remoteIp: String, userAgent: String): ConnectClientSession {
        val now = System.currentTimeMillis()
        val session = ConnectClientSession(
            id = UUID.randomUUID().toString(),
            deviceName = friendlyDeviceName(userAgent),
            remoteIp = remoteIp.ifBlank { "LAN" },
            connectedAtMs = now,
            lastSeenMs = now
        )
        sessions[session.id] = session
        return session
    }

    fun touchSession(sessionId: String) {
        sessions.computeIfPresent(sessionId) { _, existing ->
            existing.copy(lastSeenMs = System.currentTimeMillis())
        }
    }

    fun removeSession(sessionId: String) {
        sessions.remove(sessionId)
    }

    fun activeSessions(): List<ConnectClientSession> =
        sessions.values.sortedByDescending { it.connectedAtMs }

    private fun generateToken(): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object {
        private val GUEST_ALLOWED_ACTIONS = setOf(
            ConnectWebAction.SEARCH,
            ConnectWebAction.ENQUEUE,
            ConnectWebAction.IMPORT_LINK
        )

        fun friendlyDeviceName(userAgent: String): String {
            val ua = userAgent.lowercase()
            return when {
                ua.contains("iphone") -> "iPhone"
                ua.contains("ipad") -> "iPad"
                ua.contains("samsung") || ua.contains("sm-") -> "Samsung Galaxy"
                ua.contains("pixel") -> "Google Pixel"
                ua.contains("xiaomi") || ua.contains("redmi") || ua.contains("poco") -> "Xiaomi / Redmi"
                ua.contains("motorola") || ua.contains("moto ") -> "Motorola"
                ua.contains("android") -> "Celular Android"
                ua.contains("macintosh") || ua.contains("mac os") -> "Mac"
                ua.contains("windows") -> "PC Windows"
                ua.contains("linux") -> "Linux"
                else -> "Dispositivo móvil"
            }
        }
    }
}
