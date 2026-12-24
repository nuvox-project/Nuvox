package com.marco.nuvox.connect

import kotlinx.serialization.Serializable

enum class ConnectQueueInsertMode(val wireValue: String) {
    PLAY_NOW("play_now"),
    PLAY_NEXT("play_next"),
    ENQUEUE("enqueue");

    companion object {
        fun fromWire(value: String?): ConnectQueueInsertMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ENQUEUE
    }
}

@Serializable
data class ConnectWebTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artwork: String = "",
    val durationMs: Long = 0L
)

@Serializable
data class ConnectWebLyrics(
    val currentLine: String = "",
    val nextLine: String = "",
    val prevLine: String = "",
    val hasSyncedLyrics: Boolean = false
)

@Serializable
data class ConnectWebState(
    val current: ConnectWebTrack? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Int = 80,
    val muted: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: String = "OFF",
    val queue: List<ConnectWebTrack> = emptyList(),
    val queueIndex: Int = -1,
    val lyrics: ConnectWebLyrics = ConnectWebLyrics(),
    val mode: String = ConnectAccessMode.FULL_CONTROL.wireValue,
    val hostName: String = "Nuvox Desktop",
    val timestampMs: Long = 0L
)

@Serializable
data class ConnectSearchItem(
    val id: String,
    val title: String,
    val artist: String,
    val artwork: String = "",
    val durationSec: Int = 0
)

@Serializable
data class ConnectSearchResponse(
    val query: String,
    val results: List<ConnectSearchItem> = emptyList()
)

@Serializable
data class ConnectControlRequest(
    val action: String,
    val positionMs: Long? = null,
    val volume: Int? = null,
    val index: Int? = null,
    val from: Int? = null,
    val to: Int? = null,
    val keepCurrent: Boolean? = null
)

@Serializable
data class ConnectQueueAddRequest(
    val id: String,
    val title: String,
    val artist: String = "",
    val artwork: String = "",
    val durationSec: Int = 0,
    val mode: String = "enqueue"
)

@Serializable
data class ConnectLinkImportRequest(
    val url: String,
    val mode: String = "enqueue"
)

@Serializable
data class ConnectLinkImportResponse(
    val ok: Boolean,
    val message: String,
    val addedCount: Int = 0,
    val title: String = "",
    val platform: String = ""
)

@Serializable
data class ConnectApiResponse(
    val ok: Boolean,
    val error: String? = null,
    val message: String? = null
)

interface ConnectWebBridge {
    fun snapshot(): ConnectWebState
    suspend fun play()
    suspend fun pause()
    suspend fun togglePlay()
    suspend fun next()
    suspend fun previous()
    suspend fun seek(positionMs: Long)
    suspend fun setVolume(percent: Int)
    suspend fun toggleMute()
    suspend fun toggleShuffle()
    suspend fun cycleRepeat()
    suspend fun playQueueIndex(index: Int)
    suspend fun removeQueueIndex(index: Int)
    suspend fun moveQueueItem(from: Int, to: Int)
    suspend fun clearQueue(keepCurrent: Boolean)
    suspend fun search(query: String): List<ConnectSearchItem>
    suspend fun addTrack(track: ConnectSearchItem, mode: ConnectQueueInsertMode): Boolean
    suspend fun importLink(url: String, mode: ConnectQueueInsertMode): ConnectLinkImportResponse
}
