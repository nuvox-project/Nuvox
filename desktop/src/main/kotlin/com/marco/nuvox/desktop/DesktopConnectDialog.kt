package com.marco.nuvox.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.marco.nuvox.connect.ConnectAccessMode
import com.marco.nuvox.connect.ConnectClientSession
import com.marco.nuvox.connect.ConnectLanDiscovery
import com.marco.nuvox.connect.ConnectLinkImportResponse
import com.marco.nuvox.connect.ConnectNetworkInterface
import com.marco.nuvox.connect.ConnectQrGenerator
import com.marco.nuvox.connect.ConnectQrMatrix
import com.marco.nuvox.connect.ConnectQueueInsertMode
import com.marco.nuvox.connect.ConnectSearchItem
import com.marco.nuvox.connect.ConnectWebAuthManager
import com.marco.nuvox.connect.ConnectWebBridge
import com.marco.nuvox.connect.ConnectWebLyrics
import com.marco.nuvox.connect.ConnectWebServer
import com.marco.nuvox.connect.ConnectWebState
import com.marco.nuvox.connect.ConnectWebTrack
import com.marco.nuvox.data.FavoriteSong
import com.marco.nuvox.data.MediaLinkImporter
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.player.LyricLine
import com.marco.nuvox.player.LyricsRepository
import com.marco.nuvox.player.LyricsResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.Closeable
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class DesktopConnectController(
    private val player: PlayerController,
    private val uiScope: CoroutineScope
) : Closeable {

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val auth = ConnectWebAuthManager(
        initialMode = if (DesktopPreferences.connectGuestMode) {
            ConnectAccessMode.GUEST_PARTY
        } else {
            ConnectAccessMode.FULL_CONTROL
        }
    )

    private val hostName: String = runCatching { InetAddress.getLocalHost().hostName }
        .getOrDefault("Nuvox Desktop")
        .ifBlank { "Nuvox Desktop" }

    @Volatile
    private var lyricsVideoId: String? = null
    @Volatile
    private var syncedLyrics: List<LyricLine> = emptyList()
    private var lyricsFetchJob: Job? = null
    private var pushLoopJob: Job? = null
    private var sessionsCollectJob: Job? = null

    var enabled by mutableStateOf(false)
        private set
    var guestMode by mutableStateOf(DesktopPreferences.connectGuestMode)
        private set
    var interfaces by mutableStateOf<List<ConnectNetworkInterface>>(emptyList())
        private set
    var selectedInterface by mutableStateOf<ConnectNetworkInterface?>(null)
        private set
    var connectUrl by mutableStateOf<String?>(null)
        private set
    var qrMatrix by mutableStateOf<ConnectQrMatrix?>(null)
        private set
    var sessions by mutableStateOf<List<ConnectClientSession>>(emptyList())
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    private val bridge = object : ConnectWebBridge {
        override fun snapshot(): ConnectWebState = buildStateSnapshot()

        override suspend fun play() = onUi {
            if (!player.isPlaying) player.togglePlay()
        }

        override suspend fun pause() = onUi {
            if (player.isPlaying) player.togglePlay()
        }

        override suspend fun togglePlay() = onUi {
            player.togglePlay()
        }

        override suspend fun next() = onUi {
            player.next()
        }

        override suspend fun previous() = onUi {
            player.previous()
        }

        override suspend fun seek(positionMs: Long) = onUi {
            player.seekTo(positionMs)
        }

        override suspend fun setVolume(percent: Int) = onUi {
            player.setVolumeLevel(percent.coerceIn(0, 100).toFloat())
        }

        override suspend fun toggleMute() = onUi {
            player.toggleMute()
        }

        override suspend fun toggleShuffle() = onUi {
            player.toggleShuffle()
        }

        override suspend fun cycleRepeat() = onUi {
            player.cycleLoop()
        }

        override suspend fun playQueueIndex(index: Int) = onUi {
            player.jumpTo(index)
        }

        override suspend fun removeQueueIndex(index: Int) = onUi {
            player.removeQueueItem(index)
        }

        override suspend fun moveQueueItem(from: Int, to: Int) = onUi {
            player.moveQueueItem(from, to)
        }

        override suspend fun clearQueue(keepCurrent: Boolean) = onUi {
            player.clearQueue(keepCurrent)
        }

        override suspend fun search(query: String): List<ConnectSearchItem> = withContext(Dispatchers.IO) {
            YTMusicApi.searchSongs(query).take(18).map { hit ->
                ConnectSearchItem(
                    id = hit.videoId,
                    title = hit.title,
                    artist = hit.artist,
                    artwork = hit.thumbnail.ifBlank { "https://i.ytimg.com/vi/${hit.videoId}/hqdefault.jpg" },
                    durationSec = hit.duration
                )
            }
        }

        override suspend fun addTrack(track: ConnectSearchItem, mode: ConnectQueueInsertMode): Boolean {
            val song = track.toDesktopSong()
            onUi { insertSongs(listOf(song), mode) }
            return true
        }

        override suspend fun importLink(url: String, mode: ConnectQueueInsertMode): ConnectLinkImportResponse {
            val preview = MediaLinkImporter.inspectLink(url)
            val candidates = preview.tracks.filter { it.available }.take(MAX_LINK_IMPORT_TRACKS)
            if (candidates.isEmpty()) {
                return ConnectLinkImportResponse(
                    ok = false,
                    message = "No se encontraron canciones disponibles en ese enlace.",
                    platform = preview.platform.displayName
                )
            }
            val resolved = mutableListOf<Song>()
            for (item in candidates) {
                val match = MediaLinkImporter.resolveTrackToYouTube(item) ?: continue
                resolved += Song(
                    videoId = match.videoId,
                    title = match.title.ifBlank { item.title },
                    artist = match.artist.ifBlank { item.artist },
                    thumbnail = match.thumbnail.ifBlank {
                        item.thumbnail.ifBlank { "https://i.ytimg.com/vi/${match.videoId}/hqdefault.jpg" }
                    },
                    durationSec = match.duration.takeIf { it > 0 } ?: item.durationSeconds,
                    toFav = {
                        FavoriteSong(
                            match.videoId,
                            match.title.ifBlank { item.title },
                            match.artist.ifBlank { item.artist },
                            match.thumbnail.ifBlank { item.thumbnail },
                            System.currentTimeMillis()
                        )
                    }
                )
            }
            if (resolved.isEmpty()) {
                return ConnectLinkImportResponse(
                    ok = false,
                    message = "No se pudo resolver ninguna canción de ${preview.platform.displayName}.",
                    platform = preview.platform.displayName
                )
            }
            onUi { insertSongs(resolved, mode) }
            val msg = if (resolved.size == 1) {
                when (mode) {
                    ConnectQueueInsertMode.PLAY_NOW -> "Reproduciendo: ${resolved.first().title}"
                    ConnectQueueInsertMode.PLAY_NEXT -> "A continuación: ${resolved.first().title}"
                    ConnectQueueInsertMode.ENQUEUE -> "Agregada a la cola: ${resolved.first().title}"
                }
            } else {
                "Se agregaron ${resolved.size} canciones de ${preview.platform.displayName}"
            }
            return ConnectLinkImportResponse(
                ok = true,
                message = msg,
                addedCount = resolved.size,
                title = preview.title,
                platform = preview.platform.displayName
            )
        }
    }

    private val server = ConnectWebServer(
        bridge = bridge,
        auth = auth
    )

    init {
        refreshInterfaces()
        if (DesktopPreferences.connectEnabled) {
            toggleEnabled(true)
        }
    }

    fun refreshInterfaces() {
        val detected = ConnectLanDiscovery.detectLanInterfaces()
        interfaces = detected
        selectedInterface = ConnectLanDiscovery.selectPreferredInterface(
            detected,
            DesktopPreferences.connectPreferredIp.takeIf(String::isNotBlank)
        )
        rebuildQr()
    }

    fun selectInterface(iface: ConnectNetworkInterface) {
        selectedInterface = iface
        DesktopPreferences.updateConnectPreferredIp(iface.ip)
        rebuildQr()
    }

    fun toggleEnabled(enable: Boolean) {
        if (enable == enabled) return
        if (enable) {
            errorMessage = null
            refreshInterfaces()
            runCatching {
                server.start()
            }.onFailure { err ->
                errorMessage = "No se pudo iniciar el servidor local: ${err.message ?: "error de red"}"
                enabled = false
                DesktopPreferences.updateConnectEnabled(false)
                return
            }
            enabled = true
            DesktopPreferences.updateConnectEnabled(true)
            rebuildQr()
            startObservers()
        } else {
            stopObservers()
            server.stop()
            enabled = false
            sessions = emptyList()
            connectUrl = null
            qrMatrix = null
            DesktopPreferences.updateConnectEnabled(false)
        }
    }

    fun toggleGuestMode(guest: Boolean) {
        guestMode = guest
        DesktopPreferences.updateConnectGuestMode(guest)
        server.setAccessMode(
            if (guest) ConnectAccessMode.GUEST_PARTY else ConnectAccessMode.FULL_CONTROL
        )
    }

    fun regenerateQr() {
        if (!enabled) return
        server.regenerateToken()
        rebuildQr()
    }

    private fun rebuildQr() {
        if (!enabled || !server.isRunning) {
            connectUrl = null
            qrMatrix = null
            return
        }
        val ip = selectedInterface?.ip
        if (ip.isNullOrBlank()) {
            connectUrl = null
            qrMatrix = null
            errorMessage = "No se detectó una red LAN activa (Wi-Fi o Ethernet)."
            return
        }
        errorMessage = null
        val url = ConnectQrGenerator.buildConnectUrl(ip, server.boundPort, server.auth.token)
        connectUrl = url
        qrMatrix = runCatching { ConnectQrGenerator.encode(url) }.getOrNull()
    }

    private fun startObservers() {
        stopObservers()
        sessionsCollectJob = uiScope.launch {
            server.sessions.collect { list ->
                sessions = list
            }
        }
        pushLoopJob = bgScope.launch {
            var lastSignature = ""
            var lastPushedPosMs = -1L
            var lastPushedAt = 0L
            while (isActive && server.isRunning) {
                val song = player.current
                ensureLyricsFor(song)
                val state = buildStateSnapshot()
                val sig = buildString {
                    append(state.current?.id).append('|')
                    append(state.playing).append('|')
                    append(state.loading).append('|')
                    append(state.durationMs).append('|')
                    append(state.volume).append('|')
                    append(state.muted).append('|')
                    append(state.shuffle).append('|')
                    append(state.repeatMode).append('|')
                    append(state.queueIndex).append('|')
                    append(state.queue.size).append('|')
                    append(state.queue.joinToString(",") { it.id }).append('|')
                    append(state.lyrics.currentLine).append('|')
                    append(state.lyrics.nextLine).append('|')
                    append(state.mode)
                }
                val now = System.currentTimeMillis()
                val posJump = kotlin.math.abs(state.positionMs - lastPushedPosMs) > 1_600L
                val periodicSync = state.playing && (now - lastPushedAt) >= 4_000L
                if (sig != lastSignature || posJump || periodicSync) {
                    lastSignature = sig
                    lastPushedPosMs = state.positionMs
                    lastPushedAt = now
                    server.notifyStateChanged()
                }
                delay(150L)
            }
        }
    }

    private fun stopObservers() {
        pushLoopJob?.cancel()
        pushLoopJob = null
        sessionsCollectJob?.cancel()
        sessionsCollectJob = null
        lyricsFetchJob?.cancel()
        lyricsFetchJob = null
    }

    private fun ensureLyricsFor(song: Song?) {
        val id = song?.videoId
        if (id == lyricsVideoId) return
        lyricsVideoId = id
        syncedLyrics = emptyList()
        lyricsFetchJob?.cancel()
        if (song == null || id.isNullOrBlank()) return
        lyricsFetchJob = bgScope.launch {
            val sec = (song.durationSec.takeIf { it > 0 } ?: (player.lengthMs / 1000L).toInt()).coerceAtLeast(0)
            val res = runCatching {
                LyricsRepository.fetchLyrics(song.title, song.artist, null, sec, song.videoId)
            }.getOrNull()
            if (lyricsVideoId == id && res is LyricsResult.Synced) {
                syncedLyrics = res.lines
                server.notifyStateChanged()
            }
        }
    }

    private fun buildStateSnapshot(): ConnectWebState {
        val currentSong = player.current
        val posMs = player.smoothPositionMs().coerceAtLeast(0L)
        val durMs = player.lengthMs.coerceAtLeast(0L)
        val lines = syncedLyrics
        val lyrics = if (currentSong != null && lines.isNotEmpty()) {
            val offset = DesktopPreferences.lyricsOffsetForTrack(currentSong.videoId)
            val effectivePos = (posMs + offset).coerceAtLeast(0L)
            val activeIdx = LyricsRepository.currentLineIndex(lines, effectivePos)
            ConnectWebLyrics(
                prevLine = lines.getOrNull(activeIdx - 1)?.text.orEmpty(),
                currentLine = lines.getOrNull(activeIdx)?.text.orEmpty(),
                nextLine = lines.getOrNull(activeIdx + 1)?.text.orEmpty(),
                hasSyncedLyrics = true
            )
        } else {
            ConnectWebLyrics()
        }

        val queueTracks = player.queue.take(60).map { it.toConnectTrack() }
        return ConnectWebState(
            current = currentSong?.toConnectTrack(durMs),
            playing = player.isPlaying,
            loading = player.loading,
            positionMs = posMs,
            durationMs = durMs,
            volume = player.volume.toInt().coerceIn(0, 100),
            muted = player.muted,
            shuffle = player.shuffle,
            repeatMode = player.loop.name,
            queue = queueTracks,
            queueIndex = player.index,
            lyrics = lyrics,
            mode = auth.accessMode.wireValue,
            hostName = hostName,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun insertSongs(songs: List<Song>, mode: ConnectQueueInsertMode) {
        if (songs.isEmpty()) return
        when (mode) {
            ConnectQueueInsertMode.PLAY_NOW -> {
                player.playQueue(songs, 0, PlaySource("Nuvox Connect"))
            }
            ConnectQueueInsertMode.PLAY_NEXT -> {
                songs.asReversed().forEach { player.playNext(it) }
            }
            ConnectQueueInsertMode.ENQUEUE -> {
                songs.forEach { player.enqueue(it) }
            }
        }
    }

    private suspend fun onUi(block: () -> Unit) {
        withContext(uiScope.coroutineContext) {
            block()
        }
    }

    override fun close() {
        stopObservers()
        server.close()
        bgScope.cancel()
    }

    private fun Song.toConnectTrack(overrideDurationMs: Long = 0L): ConnectWebTrack = ConnectWebTrack(
        id = videoId,
        title = title,
        artist = artist,
        artwork = thumbnail.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
        durationMs = overrideDurationMs.takeIf { it > 0L } ?: (durationSec * 1000L)
    )

    private fun ConnectSearchItem.toDesktopSong(): Song = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnail = artwork.ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
        durationSec = durationSec,
        toFav = { FavoriteSong(id, title, artist, artwork, System.currentTimeMillis()) }
    )

    companion object {
        private const val MAX_LINK_IMPORT_TRACKS = 25
    }
}

@Composable
internal fun DesktopConnectButton(
    enabled: Boolean,
    connectedCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when {
        !enabled -> "Nuvox Connect (apagado)"
        connectedCount > 0 -> "Nuvox Connect ($connectedCount conectados)"
        else -> "Nuvox Connect (activo)"
    }
    Box(modifier = modifier) {
        IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
            DesktopIcon(
                imageVector = if (enabled) Icons.Filled.QrCode2 else Icons.Filled.Devices,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint = if (enabled) Green else Muted
            )
        }
        if (enabled && connectedCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 1.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Green),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (connectedCount > 9) "9+" else connectedCount.toString(),
                    color = Color.Black,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        } else if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Green)
            )
        }
    }
}

@Composable
internal fun DesktopConnectDialog(
    controller: DesktopConnectController,
    onDismiss: () -> Unit
) {
    var copied by remember { mutableStateOf(false) }
    var ifaceMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 420.dp, max = 560.dp)
                .heightIn(max = 760.dp)
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            tonalElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Green.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.QrCode2, null, tint = Green, modifier = Modifier.size(22.dp))
                        }
                        Column {
                            Text(
                                "Nuvox Connect",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextMain
                            )
                            Text(
                                text = when {
                                    !controller.enabled -> "Apagado · Controlá Nuvox desde cualquier celular"
                                    controller.sessions.isEmpty() -> "Activo · Esperando dispositivos en LAN"
                                    controller.sessions.size == 1 -> "Activo · 1 dispositivo conectado"
                                    else -> "Activo · ${controller.sessions.size} dispositivos conectados"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (controller.enabled) Green else Muted
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, "Cerrar", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }

                // Switch Encender / Apagar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(RailBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Encender Nuvox Connect", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextMain)
                        Text(
                            "Abre un servidor local seguro con QR sin instalar apps.",
                            fontSize = 12.sp,
                            color = Muted
                        )
                    }
                    Switch(
                        checked = controller.enabled,
                        onCheckedChange = controller::toggleEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Green)
                    )
                }

                // Switch Modo Invitado / Fiesta
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(RailBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Modo Invitado / Fiesta", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextMain)
                        Text(
                            "Solo permite buscar canciones o pegar links para agregar a la cola (sin pausar ni cambiar volumen).",
                            fontSize = 12.sp,
                            color = Muted
                        )
                    }
                    Switch(
                        checked = controller.guestMode,
                        onCheckedChange = controller::toggleGuestMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Green)
                    )
                }

                controller.errorMessage?.let { err ->
                    Text(err, color = ErrorRed, fontSize = 12.sp)
                }

                if (controller.enabled) {
                    // Selector de interfaz LAN
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RailBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Wifi, null, tint = Green, modifier = Modifier.size(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Interfaz de red local", fontSize = 11.sp, color = Muted)
                                Text(
                                    controller.selectedInterface?.label ?: "Sin interfaz LAN detectada",
                                    fontSize = 12.sp,
                                    color = TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (controller.interfaces.size > 1) {
                            Box {
                                TextButton(
                                    onClick = { ifaceMenuOpen = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Cambiar", fontSize = 12.sp, color = Green)
                                }
                                DropdownMenu(expanded = ifaceMenuOpen, onDismissRequest = { ifaceMenuOpen = false }) {
                                    controller.interfaces.forEach { iface ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    iface.label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (iface.ip == controller.selectedInterface?.ip) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                ifaceMenuOpen = false
                                                controller.selectInterface(iface)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = controller::refreshInterfaces, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Refresh, "Actualizar red", tint = Muted, modifier = Modifier.size(16.dp))
                        }
                    }

                    // QR + URL
                    val qr = controller.qrMatrix
                    val url = controller.connectUrl
                    if (qr != null && url != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(216.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White)
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                QrCodeCanvas(matrix = qr, modifier = Modifier.size(188.dp))
                            }
                            Text(
                                "Escaneá con la cámara de tu celular (misma red Wi-Fi)",
                                fontSize = 12.sp,
                                color = Muted
                            )

                            // URL copiable en 1 clic
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(RailBg)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable {
                                        copyToClipboard(url)
                                        copied = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = url,
                                    modifier = Modifier.weight(1f),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TextMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                    contentDescription = "Copiar URL",
                                    tint = if (copied) Green else Muted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    if (copied) "Copiado" else "Copiar",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (copied) Green else TextMain
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Sesiones activas
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Sesiones activas (${controller.sessions.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextMain
                        )
                        if (controller.sessions.isEmpty()) {
                            Text(
                                "Ningún dispositivo conectado todavía.",
                                fontSize = 12.sp,
                                color = Muted
                            )
                        } else {
                            val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                            controller.sessions.forEach { session ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RailBg)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Smartphone, null, tint = Green, modifier = Modifier.size(18.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(session.deviceName, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextMain)
                                        Text(
                                            "${session.remoteIp} · Conectado a las ${timeFmt.format(Date(session.connectedAtMs))}",
                                            fontSize = 11.sp,
                                            color = Muted
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Green)
                                    )
                                }
                            }
                        }
                    }

                    // Acciones inferiores
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = controller::regenerateQr,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerar QR / Desconectar todo", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)
                        ) {
                            Text("Listo", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCodeCanvas(matrix: ConnectQrMatrix, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val count = matrix.size
        if (count <= 0) return@Canvas
        val cell = minOf(size.width, size.height) / count.toFloat()
        val offsetX = (size.width - cell * count) / 2f
        val offsetY = (size.height - cell * count) / 2f
        for (y in 0 until count) {
            for (x in 0 until count) {
                if (matrix[x, y]) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(offsetX + x * cell, offsetY + y * cell),
                        size = Size(cell + 0.35f, cell + 0.35f)
                    )
                }
            }
        }
    }
}

private fun copyToClipboard(text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}
