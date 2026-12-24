package com.marco.nuvox.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import com.marco.nuvox.NuvoxProjectLinks
import com.marco.nuvox.data.UpdatePlatform
import com.marco.nuvox.ui.CheckForUpdates
import com.marco.nuvox.data.LibraryBackup
import com.marco.nuvox.data.LibraryImportResult
import com.marco.nuvox.player.AudioQuality
import com.marco.nuvox.player.HiFiAudioResolver
import com.marco.nuvox.player.HiFiMirrorProbeResult
import com.marco.nuvox.player.lyricsLanguageName
import kotlinx.coroutines.*
import java.awt.FileDialog
import java.awt.Desktop
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.swing.JFileChooser
import java.text.Normalizer
import kotlin.math.roundToInt

private enum class SettingsCategory(val label: String, val keywords: String) {
    ACCOUNT("Cuenta", "YouTube cookies.txt perfil sesión sincronizar cerrar sesión versión actualización repositorio portada bienvenida presentación"),
    APPEARANCE("Apariencia", "tema oscuro claro sistema color tamaño escala app size barra superior navegación panel lateral logo icono inicio animaciones modo ligero biblioteca guardados"),
    PLAYBACK("Reproducción", "mpv motor ecualizador bandas presets preamp normalizar volumen restaurar pestaña sponsorblock hardware video hifi flac lossless"),
    LIBRARY("Biblioteca", "carpeta playlist caché borrar tamaño límite descargas streaming calidad resolución audio hifi flac lossless mirror servidor personalizado letras traducción tamaño fuente fondo visual compensación datos backup"),
    WINDOW("Ventana", "minimizar bandeja tray mini reproductor controles hover posición reset skins clásico cassette vinilo y2k recordar tamaño borde barra compacta extra"),
    MAINTENANCE("Mantenimiento", "sistema windows inicio iniciar carpeta registro diagnóstico logs datos borrar restablecer fábrica reset"),
    SHORTCUTS("Atajos", "shortcuts teclado buscar espacio atrás adelante ctrl navegación pestañas pausa pista siguiente anterior volumen silenciar mini panel zoom reasignar limpiar restaurar")
}

private fun normalizeSettingsQuery(value: String): String =
    Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

private val settingsStopWords = setOf("a", "al", "de", "del", "el", "en", "la", "las", "los", "y")

internal fun readDesktopPalette(file: File): DesktopPalette {
    val id = runCatching { file.readText().trim() }.getOrNull()
    return desktopPalettes.firstOrNull { it.id == id } ?: desktopPalettes.first()
}

internal fun saveDesktopPalette(file: File, palette: DesktopPalette): Boolean = runCatching {
    val temporary = Files.createTempFile(file.absoluteFile.parentFile.toPath(), "nuvox-theme-", ".tmp")
    try {
        temporary.toFile().writeText(palette.id)
        try {
            Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        runCatching { Files.deleteIfExists(temporary) }
    }
}.isSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopSettings(
    dir: File,
    equalizerAvailable: Boolean,
    equalizerState: DesktopEqualizerState,
    equalizerCustomProfiles: List<DesktopEqualizerProfile>,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onEqualizerPreamp: (Float) -> Unit,
    onEqualizerAutoPreamp: (Boolean) -> Unit,
    onEqualizerBassBoost: (Float) -> Unit,
    onEqualizerStereoWidth: (Float) -> Unit,
    onEqualizerVocalAttenuation: (Boolean) -> Unit = {},
    onSaveEqualizerProfile: (String) -> Unit,
    onRenameEqualizerProfile: (String, String) -> Unit,
    onDeleteEqualizerProfile: (String) -> Unit,
    onResetEqualizer: () -> Unit,
    selectedPalette: DesktopPalette,
    paletteError: Boolean,
    onPalette: (DesktopPalette) -> Unit,
    selectedLogo: DesktopLogo,
    logoError: Boolean,
    onLogo: (DesktopLogo) -> Unit,
    onImportSpotify: () -> Unit,
    onShowWelcomeCover: () -> Unit = {},
    downloadPaths: List<String>,
    canDeleteDownloads: Boolean,
    onDeleteDownloads: () -> Unit,
    factoryResetReady: Boolean,
    onFactoryReset: (includeDownloads: Boolean) -> String?,
    onProbeHiFiMirror: suspend (String) -> HiFiMirrorProbeResult = { HiFiAudioResolver().probeMirror(it) },
    onRefreshHiFiMirrors: suspend () -> Int = { HiFiAudioResolver().refreshMirrors().size },
    onCustomHiFiMirrorChanged: () -> Unit = {},
    accountContent: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var playbackError by remember { mutableStateOf("") }
    var overwrite by remember { mutableStateOf<File?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmFactoryReset by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(SettingsCategory.ACCOUNT) }
    var search by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    val terms = remember(search) {
        normalizeSettingsQuery(search.trim()).split(Regex("\\s+")).filter { it.isNotBlank() && it !in settingsStopWords }
    }
    val matches = remember(terms, category) {
        if (terms.isEmpty()) listOf(category) else SettingsCategory.entries.filter { candidate ->
            val index = normalizeSettingsQuery(candidate.label + " " + candidate.keywords)
            terms.all { it in index }
        }
    }
    fun libraryGroup(keywords: String): Boolean =
        SettingsCategory.LIBRARY in matches && (terms.isEmpty() || "biblioteca" in terms ||
            terms.any { it in normalizeSettingsQuery(keywords) })
    LaunchedEffect(category, search) { scroll.scrollTo(0) }
    val downloadBytes by produceState(0L, downloadPaths) {
        value = withContext(Dispatchers.IO) { downloadPaths.distinct().sumOf { File(it).length() } }
    }
    var imageBytes by remember { mutableLongStateOf(desktopImageCacheBytes()) }
    LaunchedEffect(matches, DesktopLayoutPreferences.imageCacheMiB) {
        if (SettingsCategory.LIBRARY in matches) {
            while (true) {
                imageBytes = desktopImageCacheBytes()
                delay(1500)
            }
        }
    }
    fun transfer(file: File, export: Boolean) {
        busy = true
        val audioDownloads = DesktopPreferences.audioDownloads
        scope.launch {
            try {
                message = withContext(Dispatchers.IO) {
                    if (export) {
                        val tmp = File.createTempFile("nuvox-", ".tmp", file.absoluteFile.parentFile)
                        try {
                            tmp.writeText(LibraryBackup.exportLibrary(dir))
                            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                        } finally { tmp.delete() }
                        "Copia guardada en ${file.name}."
                    } else {
                        when (val result = LibraryBackup.importLibrary(
                            dir, file.readText(), audioDownloads, listOf(DesktopPreferences.defaultAudioDownloads)
                        )) {
                            is LibraryImportResult.Success -> result.summary()
                            is LibraryImportResult.Error -> result.message
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = "No se pudo procesar la copia: ${e.localizedMessage.orEmpty()}" }
            finally { busy = false }
        }
    }
    fun choose(export: Boolean) {
        val dialog = FileDialog(null as Frame?, if (export) "Guardar biblioteca" else "Importar biblioteca",
            if (export) FileDialog.SAVE else FileDialog.LOAD)
        val file = try {
            dialog.file = if (export) "Nuvox-biblioteca.json" else "*.json"
            dialog.isVisible = true
            dialog.files.firstOrNull()
        } finally { dialog.dispose() } ?: return
        if (export && file.exists()) overwrite = file else transfer(file, export)
    }
    fun savePlayback(update: () -> Unit) {
        playbackError = try {
            update()
            ""
        } catch (_: IOException) {
            "No se pudo guardar el ajuste de reproducción."
        }
    }
    fun setDownloadFolder(folder: File?) {
        try {
            DesktopPreferences.updateDownloadFolder(folder)
            message = "Carpeta de descargas actualizada."
        } catch (e: IOException) {
            message = e.localizedMessage ?: "No se pudo guardar la carpeta de descargas."
        } catch (_: SecurityException) {
            message = "No se pudo acceder a la carpeta de descargas."
        }
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(
            Modifier.width(146.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow).verticalScroll(rememberScrollState())
                .padding(6.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SettingsCategory.entries.forEach { entry ->
                val selected = search.isBlank() && category == entry
                Text(
                    entry.label,
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected, role = Role.Tab) { category = entry; search = "" }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(search, { search = it }, Modifier.widthIn(max = 540.dp).fillMaxWidth(), singleLine = true,
                label = { Text("Buscar en ajustes") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                shape = RoundedCornerShape(28.dp))
            if (DesktopLayoutPreferences.error) Text("No se pudo guardar el ajuste.", color = MaterialTheme.colorScheme.error)
            Column(
                Modifier.widthIn(max = 880.dp).fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (matches.isEmpty()) Text("No se encontraron ajustes para «${search.trim()}».")
                if (SettingsCategory.ACCOUNT in matches) SettingsSection("Cuenta de YouTube") { accountContent() }

                if (SettingsCategory.APPEARANCE in matches) SettingsSection("Apariencia") {
                    SettingsRow(Icons.Filled.Palette, "Tema", "El tema del sistema sigue la configuración de la computadora.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopColorMode.entries.forEach { mode ->
                            val swatch = if (mode == DesktopColorMode.LIGHT) Color(0xFFF1F5F1) else Color(0xFF18211C)
                            FilterChip(mode == DesktopLayoutPreferences.colorMode, { DesktopLayoutPreferences.colorMode = mode },
                                label = { Text(mode.label) },
                                leadingIcon = { Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(swatch)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))) })
                        }
                    }
                    SettingsRow(Icons.Filled.Palette, "Paleta de Nuvox", "Elegí el acento y las formas.")
                    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                        if (maxWidth >= 490.dp) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                desktopPalettes.forEach { palette ->
                                    PaletteOption(palette, palette == selectedPalette, Modifier.weight(1f)) { onPalette(palette) }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                desktopPalettes.forEach { palette ->
                                    PaletteOption(palette, palette == selectedPalette, Modifier.fillMaxWidth()) { onPalette(palette) }
                                }
                            }
                        }
                    }
                    if (paletteError) {
                        Text("No se pudo guardar el estilo en esta PC.", color = MaterialTheme.colorScheme.error)
                    }
                    SettingsDivider()
                    SettingsRow(Icons.Filled.Wallpaper, "Ícono de la ventana")
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DesktopLogo.entries.forEach { logo ->
                            val selected = logo == selectedLogo
                            val shape = RoundedCornerShape(12.dp)
                            val colors = MaterialTheme.colorScheme
                            Column(
                                Modifier.clip(shape).background(colors.surfaceContainerLow)
                                    .border(1.dp, if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f), shape)
                                    .selectable(selected = selected, role = Role.RadioButton) { onLogo(logo) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(BitmapPainter(useResource(logo.resource, ::loadImageBitmap)), null, Modifier.size(44.dp))
                                Text(logo.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (logoError) Text("No se pudo guardar el ícono en esta PC.", color = MaterialTheme.colorScheme.error)
                    SettingsDivider()
                    SettingsSlider("Escala de interfaz", "Atajos Ctrl+Más, Ctrl+Menos y Ctrl+0.",
                        DesktopLayoutPreferences.uiScale, 75..150, 5, "%") { DesktopLayoutPreferences.uiScale = it }
                    TextButton({ DesktopLayoutPreferences.uiScale = 100 }) { Text("Restablecer escala al 100%") }
                    SettingsChoice(Icons.Filled.LibraryMusic, "Panel lateral", "Se aplica a Música y Tube.",
                        DesktopLayoutPreferences.sidebarMode, DesktopSidebarMode.entries, { it.label }) { DesktopLayoutPreferences.sidebarMode = it }
                    SettingsToggle("Mostrar marca Nuvox", "Identidad en la barra superior.", DesktopLayoutPreferences.showBrand) { DesktopLayoutPreferences.showBrand = it }
                    SettingsToggle("Mostrar accesos rápidos", "Biblioteca y Descargas quedan en un menú al ocultar los iconos.",
                        DesktopLayoutPreferences.showQuickActions) { DesktopLayoutPreferences.showQuickActions = it }
                    SettingsToggle("Accesos de Inicio", "Muestra Biblioteca, Explorar, Historial y Descargas.",
                        DesktopLayoutPreferences.showHomeShortcuts) { DesktopLayoutPreferences.showHomeShortcuts = it }
                    SettingsToggle("Reproducido recientemente en Inicio", "El historial completo sigue disponible en Biblioteca.",
                        DesktopLayoutPreferences.showHomeRecents) { DesktopLayoutPreferences.showHomeRecents = it }
                    SettingsToggle("Reducir animaciones", "Reduce transiciones de color, carruseles y desplazamiento de letras.",
                        DesktopLayoutPreferences.reduceMotion) { DesktopLayoutPreferences.reduceMotion = it }
                }

                if (SettingsCategory.PLAYBACK in matches) SettingsSection("Reproducción") {
                    SettingsRow(Icons.Filled.MusicNote, "Motor de audio", if (!equalizerAvailable) "Salida del sistema" else "libmpv · salida predeterminada del sistema")
                    if (equalizerAvailable) {
                        DesktopEqualizerConsole(
                            state = equalizerState,
                            customProfiles = equalizerCustomProfiles,
                            onEnabledChange = onEqualizerEnabled,
                            onSelectPreset = onEqualizerPreset,
                            onBandChange = onBandChange,
                            onPreampChange = onEqualizerPreamp,
                            onAutoPreampChange = onEqualizerAutoPreamp,
                            onBassBoostChange = onEqualizerBassBoost,
                            onStereoWidthChange = onEqualizerStereoWidth,
                            onVocalAttenuationChange = onEqualizerVocalAttenuation,
                            onSaveProfile = onSaveEqualizerProfile,
                            onRenameProfile = onRenameEqualizerProfile,
                            onDeleteProfile = onDeleteEqualizerProfile,
                            onReset = onResetEqualizer
                        )
                        SettingsToggle("Normalizar volumen", "Ajusta las diferencias de volumen durante la reproducción.",
                            DesktopLayoutPreferences.normalizeVolume) { DesktopLayoutPreferences.normalizeVolume = it }
                    }
                    SettingsToggle("Restaurar pestaña y cola", "Recupera la última sección, la cola y la posición sin reproducir al iniciar.",
                        DesktopLayoutPreferences.restoreSession) { DesktopLayoutPreferences.restoreSession = it }
                    SettingsRow(Icons.Filled.Memory, "Decodificación por hardware", "Se aplica al abrir un video en Tube.") {
                        Switch(DesktopPreferences.hardwareDecoding, onCheckedChange = {
                            savePlayback { DesktopPreferences.updateHardwareDecoding(it) }
                        })
                    }
                    SettingsRow(Icons.Filled.Shield, "SponsorBlock", "Omití automáticamente los tipos de segmento que elijas.") {
                        Switch(DesktopSponsorBlock.enabled, onCheckedChange = {
                            savePlayback { DesktopSponsorBlock.updateEnabled(it) }
                        })
                    }
                    if (DesktopSponsorBlock.enabled) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            sponsorCategoryLabels.forEach { (id, label) ->
                                val selected = id in DesktopSponsorBlock.categories
                                FilterChip(selected, { savePlayback { DesktopSponsorBlock.updateCategory(id, !selected) } },
                                    label = { Text(label) }, shape = RoundedCornerShape(50))
                            }
                        }
                    }
                }

                if (libraryGroup("calidad audio hifi flac lossless mirror servidor personalizado streaming video resolución tube descarga")) SettingsSection("Calidad de audio y video") {
                    var customMirrorInput by remember(DesktopPreferences.customHiFiMirrorUrl) {
                        mutableStateOf(DesktopPreferences.customHiFiMirrorUrl)
                    }
                    var mirrorActionBusy by remember { mutableStateOf(false) }
                    var mirrorStatusText by remember { mutableStateOf<String?>(null) }
                    var mirrorStatusOk by remember { mutableStateOf<Boolean?>(null) }

                    SettingsChoice(
                        Icons.Filled.HighQuality, "Calidad de audio", "Para streaming y nuevas descargas de música.",
                        DesktopPreferences.audioQuality, AudioQuality.entries,
                        label = {
                            when (it) {
                                AudioQuality.HIGH -> "Alta"
                                AudioQuality.NORMAL -> "Normal"
                                AudioQuality.DATA_SAVER -> "Ahorro de datos"
                            }
                        },
                        onSelect = { savePlayback { DesktopPreferences.updateAudioQuality(it) } }
                    )
                    SettingsToggle(
                        title = "Preferir audio HiFi FLAC (cuando esté disponible)",
                        detail = "Busca streams FLAC verificados (Tidal HiFi, Qobuz, Archive.org) y vuelve automáticamente a YouTube Music si no hay coincidencia.",
                        value = DesktopPreferences.preferHiFiFlac,
                        onChange = { savePlayback { DesktopPreferences.updatePreferHiFiFlac(it) } }
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customMirrorInput,
                            onValueChange = { raw ->
                                customMirrorInput = raw
                                mirrorStatusText = null
                                mirrorStatusOk = null
                                savePlayback {
                                    DesktopPreferences.updateCustomHiFiMirrorUrl(raw)
                                    onCustomHiFiMirrorChanged()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Servidor HiFi personalizado (opcional)") },
                            placeholder = { Text("https://...") },
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val target = customMirrorInput.trim()
                                    if (target.isEmpty() || mirrorActionBusy) return@FilledTonalButton
                                    mirrorActionBusy = true
                                    mirrorStatusText = "Probando servidor..."
                                    mirrorStatusOk = null
                                    scope.launch {
                                        try {
                                            val result = onProbeHiFiMirror(target)
                                            mirrorStatusOk = result.available
                                            mirrorStatusText = if (result.available) {
                                                "Conectado · ${result.latencyMs} ms"
                                            } else {
                                                if (result.detail.isNotBlank()) "No disponible (${result.detail})" else "No disponible"
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            mirrorStatusOk = false
                                            mirrorStatusText = "No disponible"
                                        } finally {
                                            mirrorActionBusy = false
                                        }
                                    }
                                },
                                enabled = !mirrorActionBusy && customMirrorInput.isNotBlank()
                            ) {
                                Text("Probar")
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (mirrorActionBusy) return@FilledTonalButton
                                    mirrorActionBusy = true
                                    mirrorStatusText = "Actualizando mirrors..."
                                    mirrorStatusOk = null
                                    scope.launch {
                                        try {
                                            val activeCount = onRefreshHiFiMirrors()
                                            mirrorStatusOk = activeCount > 0
                                            mirrorStatusText = "Mirrors actualizados · $activeCount activos"
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            mirrorStatusOk = false
                                            mirrorStatusText = "No se pudieron actualizar los mirrors"
                                        } finally {
                                            mirrorActionBusy = false
                                        }
                                    }
                                },
                                enabled = !mirrorActionBusy
                            ) {
                                Text("Actualizar mirrors")
                            }
                            mirrorStatusText?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (mirrorStatusOk) {
                                        true -> MaterialTheme.colorScheme.primary
                                        false -> MaterialTheme.colorScheme.error
                                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                    SettingsChoice(
                        Icons.Filled.OndemandVideo, "Resolución preferida de Tube", "Se aplica al abrir un video.",
                        DesktopPreferences.maxVideoHeight, DesktopPreferences.videoHeights,
                        label = { if (it == 0) "Auto (hasta 1080p)" else "${it}p" },
                        onSelect = { savePlayback { DesktopPreferences.updateVideoHeight(it) } }
                    )
                }
                if (libraryGroup("letras fuente traducción idioma tamaño compensación fondo visual")) SettingsSection("Letras") {
                    SettingsChoice(
                        Icons.Filled.Subtitles, "Compensación de letras", "Se usa en canciones sin ajuste propio.",
                        DesktopPreferences.lyricsOffsetMs, DesktopPreferences.lyricsOffsets,
                        label = { offset ->
                            val sign = if (offset > 0) "+" else ""
                            "$sign${(offset / 1000.0).toString().replace('.', ',')} s"
                        },
                        onSelect = { savePlayback { DesktopPreferences.updateLyricsOffset(it) } }
                    )
                    SettingsDivider()
                    SettingsChoice(Icons.Filled.Subtitles, "Idioma de traducción de letras", "Idioma inicial en el panel de letras.",
                        DesktopLayoutPreferences.lyricsLanguage, desktopLyricsTranslator.languages,
                        ::lyricsLanguageName) { DesktopLayoutPreferences.lyricsLanguage = it }
                    SettingsChoice(Icons.Filled.Subtitles, "Fuente de letras", "Se usa para letras sincronizadas y texto completo.",
                        DesktopLayoutPreferences.lyricsFont, listOf("Predeterminada", "Serif", "Monoespaciada"), { it }) { DesktopLayoutPreferences.lyricsFont = it }
                    SettingsSlider("Tamaño de letras", "Tamaño del texto en el panel.", DesktopLayoutPreferences.lyricsSize,
                        14..38, 2, " sp") { DesktopLayoutPreferences.lyricsSize = it }
                    SettingsToggle("Fondo de portada en letras", "Usa los colores de la carátula como fondo.",
                        DesktopLayoutPreferences.lyricsArtwork) { DesktopLayoutPreferences.lyricsArtwork = it }
                }
                if (libraryGroup("archivos carpeta playlists copia exportar importar descargas borrar datos espacio")) SettingsSection("Biblioteca y descargas") {
                    SettingsRow(Icons.Filled.Folder, "Carpeta de descargas", "Los cambios se aplican a las próximas descargas.")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DownloadPath("Audio", DesktopPreferences.audioDownloads.path)
                            DownloadPath("Tube", DesktopPreferences.videoDownloads.path)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(onClick = {
                                    val chooser = JFileChooser(DesktopPreferences.audioDownloads.takeIf { it.isDirectory }).apply {
                                        dialogTitle = "Elegir carpeta de descargas"
                                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                                    }
                                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) setDownloadFolder(chooser.selectedFile)
                                }, enabled = !busy) { Text("Cambiar carpeta") }
                                FilledTonalButton(onClick = { setDownloadFolder(null) }, enabled = !busy) { Text("Restablecer") }
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(Icons.Filled.Backup, "Copia de biblioteca", "Compartí tu biblioteca con Nuvox App mediante un archivo JSON.") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            FilledTonalButton(onClick = { choose(true) }, enabled = !busy) { Text("Exportar copia") }
                            FilledTonalButton(onClick = { choose(false) }, enabled = !busy) { Text("Importar copia") }
                        }
                    }
                    SettingsDivider()
                    SettingsRow(Icons.Filled.LibraryMusic, "Playlists", "Importá desde Spotify, YouTube o YouTube Music.") {
                        FilledTonalButton(onClick = onImportSpotify, enabled = !busy) { Text("Importar playlist") }
                    }
                    SettingsDivider()
                    SettingsRow(Icons.Filled.Folder, "Descargas guardadas",
                        "${downloadPaths.size} archivos · ${formatDesktopBytes(downloadBytes)}") {
                        FilledTonalButton({ confirmDelete = true }, enabled = downloadPaths.isNotEmpty() && canDeleteDownloads) {
                            Text("Borrar descargas")
                        }
                    }
                }
                if (libraryGroup("caché límite tamaño espacio limpiar almacenamiento")) SettingsSection("Caché") {
                    SettingsSlider("Límite de caché de imágenes", "Memoria reservada para portadas y avatares.",
                        DesktopLayoutPreferences.imageCacheMiB, 16..256, 16, " MiB") { DesktopLayoutPreferences.imageCacheMiB = it }
                    SettingsRow(Icons.Filled.Storage, "Caché", "${formatDesktopBytes(imageBytes)} de imágenes en memoria. El botón también limpia enlaces y traducciones.") {
                        FilledTonalButton(onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    clearDesktopCache()
                                    message = "Caché limpiada."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    message = "No se pudo limpiar toda la caché."
                                } finally {
                                    busy = false
                                }
                            }
                        }, enabled = !busy) { Text("Limpiar caché") }
                    }
                }
                if (SettingsCategory.LIBRARY in matches && busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (SettingsCategory.LIBRARY in matches && message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)

                if (SettingsCategory.ACCOUNT in matches) SettingsSection("Versión y actualizaciones") {
                    val version = System.getProperty("nuvox.desktop.version")
                    CheckForUpdates(dir, UpdatePlatform.DESKTOP, version)
                    SettingsRow(
                        title = "Nuvox Desktop",
                        icon = {
                            Image(
                                BitmapPainter(useResource(selectedLogo.resource, ::loadImageBitmap)),
                                null, Modifier.size(46.dp)
                            )
                        },
                        detail = {
                            if (version != null) {
                                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text("v$version", Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                            FilledTonalButton(onClick = onShowWelcomeCover) {
                                Text("Ver portada de presentación")
                            }
                            FilledTonalButton(onClick = { uriHandler.openUri(NuvoxProjectLinks.REPOSITORY) }) {
                                Text("Repositorio en GitHub")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Filled.OpenInNew, null, Modifier.size(16.dp))
                            }
                            FilledTonalButton(onClick = { uriHandler.openUri(NuvoxProjectLinks.DESKTOP_RELEASES) }) {
                                Text("Releases")
                            }
                        }
                    }
                }
                if (SettingsCategory.WINDOW in matches) SettingsSection("Ventana") {
                    SettingsToggle("Mini reproductor al minimizar", "Muestra una ventana flotante mientras hay una pista cargada.",
                        DesktopPreferences.miniPlayerOnMinimize) { savePlayback { DesktopPreferences.updateMiniPlayerOnMinimize(it) } }
                    SettingsToggle("Controles del mini al pasar el cursor", "Los controles también aparecen al navegar con el teclado.",
                        DesktopLayoutPreferences.miniHoverControls) { DesktopLayoutPreferences.miniHoverControls = it }
                    SettingsChoice(Icons.Filled.Palette, "Estilo del mini reproductor", "Cambia la carátula, la forma y el color.",
                        DesktopLayoutPreferences.miniSkin, DesktopMiniSkin.entries, { it.label }) { DesktopLayoutPreferences.miniSkin = it }
                    SettingsRow(Icons.Filled.OndemandVideo, "Posición del mini reproductor", "Arrastrá la ventana para moverla.") {
                        TextButton({ DesktopLayoutPreferences.miniPosition = "" }) { Text("Restablecer posición") }
                    }
                    if (java.awt.SystemTray.isSupported()) {
                        SettingsToggle("Minimizar a la bandeja", "Restaurá Nuvox desde el icono de la bandeja.",
                            DesktopLayoutPreferences.minimizeToTray) { DesktopLayoutPreferences.minimizeToTray = it }
                    }
                    SettingsToggle("Borde fino de ventana", "Dibuja un contorno suave dentro de la ventana.",
                        DesktopLayoutPreferences.thinWindowBorder) { DesktopLayoutPreferences.thinWindowBorder = it }
                    SettingsToggle("Recordar tamaño y posición", "Restaura la geometría de la ventana al iniciar.",
                        DesktopLayoutPreferences.rememberWindow) { DesktopLayoutPreferences.rememberWindow = it }
                    SettingsToggle("Barra de reproducción compacta", "Reduce el tamaño de la portada y el espaciado.",
                        DesktopLayoutPreferences.compactPlayer) { DesktopLayoutPreferences.compactPlayer = it }
                    SettingsToggle("Mostrar controles extra", "Mantiene visibles velocidad, temporizador, favoritos y otras acciones.",
                        DesktopLayoutPreferences.extraPlayerControls) { DesktopLayoutPreferences.extraPlayerControls = it }
                }
                if (SettingsCategory.MAINTENANCE in matches) SettingsSection("Sistema y mantenimiento") {
                    val launcher = remember { desktopStartupLauncher() }
                    if (launcher != null) {
                        var startupEnabled by remember { mutableStateOf<Boolean?>(null) }
                        var startupBusy by remember { mutableStateOf(false) }
                        LaunchedEffect(launcher) { startupEnabled = isDesktopStartupEnabled() }
                        SettingsRow(Icons.Filled.Home, "Iniciar con Windows", "Abre Nuvox al iniciar sesión en esta cuenta de Windows.") {
                            Switch(startupEnabled == true, enabled = startupEnabled != null && !startupBusy, onCheckedChange = { checked ->
                                startupBusy = true
                                scope.launch {
                                    try {
                                        if (setDesktopStartup(launcher, checked)) {
                                            startupEnabled = checked
                                            message = ""
                                        } else {
                                            message = "No se pudo cambiar el inicio con Windows."
                                        }
                                    } finally {
                                        startupBusy = false
                                    }
                                }
                            })
                        }
                    } else {
                        SettingsRow(Icons.Filled.Home, "Iniciar con Windows", "Disponible desde la aplicación empaquetada para Windows.")
                    }
                    SettingsRow(Icons.Filled.Folder, "Carpeta de datos", dir.parentFile.absolutePath) {
                        FilledTonalButton({
                            message = runCatching { Desktop.getDesktop().open(dir.parentFile) }
                                .fold({ "" }, { "No se pudo abrir la carpeta de datos." })
                        }, enabled = Desktop.isDesktopSupported()) { Text("Abrir carpeta") }
                    }
                    SettingsRow(Icons.Filled.Storage, "Registro de diagnóstico", "Eventos de inicio, cierre y fallos del reproductor.") {
                        FilledTonalButton({
                            message = runCatching { Desktop.getDesktop().open(desktopLogFile) }
                                .fold({ "" }, { "No se pudo abrir el registro de diagnóstico." })
                        }, enabled = Desktop.isDesktopSupported() && desktopLogFile.isFile) { Text("Abrir registro") }
                    }
                    SettingsRow(Icons.Filled.Palette, "Restablecer personalización", "Vuelve a los valores de interfaz y audio de este rediseño.") {
                        FilledTonalButton({ confirmReset = true }) { Text("Restablecer") }
                    }
                    SettingsRow(Icons.Filled.Storage, "Restablecer aplicación", "Borra los datos locales y vuelve a abrir Nuvox con los valores de fábrica.") {
                        FilledTonalButton({ confirmFactoryReset = true }, enabled = !busy && factoryResetReady) { Text("Borrar todos los datos") }
                    }
                    if (!factoryResetReady) Text("Esperá a que terminen las descargas o la sincronización para restablecer Nuvox.")
                    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
                }
                if (SettingsCategory.SHORTCUTS in matches) SettingsSection("Atajos de teclado") {
                    DesktopShortcutSettings()
                }
                if (playbackError.isNotBlank()) Text(playbackError, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmReset) {
        AlertDialog({ confirmReset = false }, title = { Text("Restablecer personalización") },
            text = { Text("Se restablecerán los ajustes de interfaz, el ecualizador y los atajos. Se conservarán tu cuenta y biblioteca.") },
            confirmButton = { TextButton({ confirmReset = false; DesktopLayoutPreferences.reset(); onResetEqualizer() }) { Text("Restablecer") } },
            dismissButton = { TextButton({ confirmReset = false }) { Text("Cancelar") } })
    }
    if (confirmDelete) {
        AlertDialog({ confirmDelete = false }, title = { Text("Borrar descargas") },
            text = { Text("Se eliminarán las copias locales de música y Tube registradas por Nuvox. Podés volver a descargarlas.") },
            confirmButton = { TextButton({ confirmDelete = false; onDeleteDownloads() }, enabled = canDeleteDownloads) { Text("Borrar") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancelar") } })
    }
    if (confirmFactoryReset) {
        var verification by remember { mutableStateOf("") }
        var includeDownloads by remember { mutableStateOf(false) }
        var failure by remember { mutableStateOf<String?>(null) }
        AlertDialog({ confirmFactoryReset = false }, title = { Text("Borrar todos los datos de Nuvox") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Se eliminarán la sesión de YouTube y las cookies guardadas en Nuvox, los favoritos y playlists locales, las preferencias, el tema, la escala, los atajos, la posición de ventana, la caché, el historial y la cola guardada.")
                    Text("Los archivos cookies.txt que importaste desde otras carpetas se conservan. Nuvox se abrirá de nuevo con los valores de fábrica.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(includeDownloads, { includeDownloads = it }, Modifier.semantics {
                            contentDescription = "Incluir descargas locales"
                        })
                        Text("Incluir descargas locales registradas por Nuvox")
                    }
                    OutlinedTextField(verification, { verification = it }, singleLine = true,
                        label = { Text("Escribí BORRAR para confirmar") })
                    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton({ failure = onFactoryReset(includeDownloads) },
                    enabled = verification.trim() == "BORRAR" && factoryResetReady) { Text("Restablecer aplicación") }
            },
            dismissButton = { TextButton({ confirmFactoryReset = false }) { Text("Cancelar") } })
    }
    overwrite?.let { file ->
        AlertDialog(onDismissRequest = { overwrite = null }, title = { Text("Reemplazar copia") },
            text = { Text("Ya existe ${file.name}. ¿Querés reemplazarlo?") },
            confirmButton = { TextButton({ overwrite = null; transfer(file, true) }) { Text("Reemplazar") } },
            dismissButton = { TextButton({ overwrite = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun DesktopShortcutSettings() {
    val bindings = DesktopLayoutPreferences.shortcuts
    var capture by remember { mutableStateOf<DesktopShortcut?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save(change: () -> String?): Boolean {
        error = try { change() } catch (_: IOException) { "No se pudieron guardar los atajos." }
        return error == null
    }
    TextButton({ save { bindings.restoreDefaults(); null } }) { Text("Restaurar atajos por defecto") }
    if (capture == null) error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    for (playback in listOf(true, false)) {
        Text(if (playback) "Reproducción" else "Navegación y ventana", style = MaterialTheme.typography.titleSmall)
        DesktopShortcut.entries.filter { it.playback == playback }.forEach { action ->
            val shortcut = bindings.chord(action)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(action.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton({ error = null; capture = action }, Modifier.semantics {
                    contentDescription = "Reasignar ${action.label}"
                }) {
                    Text(shortcut?.label ?: "Sin asignar", fontFamily = FontFamily.Monospace)
                }
                TextButton({ save { bindings.assign(action, null) } }, enabled = shortcut != null) { Text("Desactivar") }
            }
        }
    }
    Text("Atajos fijos: Alt+←/→ para el historial, Ctrl+4 para Fiesta, Ctrl+7 para la pestaña Buscar y Ctrl++, Ctrl+− o Ctrl+0 para la escala.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val action = capture ?: return
    var proposed by remember(action) { mutableStateOf<DesktopKeyChord?>(null) }
    val colors = MaterialTheme.colorScheme
    DialogWindow(
        onCloseRequest = { capture = null; error = null },
        title = "Reasignar atajo",
        state = rememberDialogState(size = DpSize(480.dp, 280.dp)),
        resizable = false,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                Key.Escape -> { capture = null; error = null; true }
                Key.Tab, Key.Enter -> false
                else -> {
                    event.desktopChord()?.let { proposed = it; error = null }
                    true
                }
            }
        }
    ) {
        MaterialTheme(colorScheme = colors) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(action.label, style = MaterialTheme.typography.titleLarge)
                    Text("Presioná la combinación que querés asignar.")
                    Text(proposed?.label ?: "Esperando una combinación…", fontFamily = FontFamily.Monospace)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({ capture = null; error = null }) { Text("Cancelar") }
                        TextButton({
                            proposed?.let { if (save { bindings.assign(action, it) }) capture = null }
                        }, enabled = proposed != null) { Text("Guardar") }
                    }
                }
            }
        }
    }
}

private val sponsorCategoryLabels = mapOf(
    "music_offtopic" to "Secciones sin música",
    "sponsor" to "Patrocinios",
    "intro" to "Intros",
    "outro" to "Créditos finales",
    "selfpromo" to "Autopromoción"
)

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            Modifier.padding(bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

private fun formatDesktopBytes(bytes: Long): String =
    if (bytes < 1024L) "$bytes B" else if (bytes < 1024L * 1024) "${bytes / 1024} KiB"
    else String.format(java.util.Locale.getDefault(), "%.1f MiB", bytes / (1024.0 * 1024))

@Composable
private fun SettingsToggle(title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun SettingsSlider(title: String, detail: String, value: Int, range: IntRange, step: Int, unit: String, onChange: (Int) -> Unit) {
    var drag by remember(value) { mutableStateOf<Float?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail.isNotBlank()) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        Text("${(drag ?: value.toFloat()).roundToInt()}$unit", style = MaterialTheme.typography.labelLarge)
    }
    Slider(drag ?: value.toFloat(), { drag = it }, valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first) / step - 1, onValueChangeFinished = {
            drag?.roundToInt()?.let(onChange)
            drag = null
        })
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(start = 50.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
}

@Composable
private fun SettingsRow(
    image: ImageVector,
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    SettingsRow(
        title = title,
        icon = {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    Icon(image, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        detail = {
            if (subtitle != null) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        },
        action = action
    )
}

@Composable
private fun SettingsRow(
    title: String,
    icon: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    action: (@Composable () -> Unit)?
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth >= 420.dp
        val actionWidth = maxWidth * 0.53f
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    detail()
                }
                if (inline && action != null) {
                    Box(Modifier.widthIn(max = actionWidth), contentAlignment = Alignment.CenterEnd) { action() }
                }
            }
            if (!inline && action != null) {
                Box(Modifier.align(Alignment.End)) { action() }
            }
        }
    }
}

@Composable
private fun DownloadPath(label: String, path: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.width(42.dp), style = MaterialTheme.typography.labelMedium)
        Text(
            path,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun <T> SettingsChoice(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(icon, title, subtitle) {
        Box {
            FilledTonalButton(onClick = { expanded = true }) {
                Text(label(selected))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
            }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        trailingIcon = if (option == selected) { { Icon(Icons.Filled.Check, null) } } else null,
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteOption(palette: DesktopPalette, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = palette.panelShape
    Column(
        modifier.clip(shape).background(palette.card)
            .border(1.dp, if (selected) palette.accent else palette.muted.copy(alpha = 0.28f), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PalettePreview(palette)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(palette.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            if (selected) {
                DesktopIcon(Icons.Filled.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
            }
        }
        Text(palette.description, color = palette.muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PalettePreview(palette: DesktopPalette) {
    val icons = listOf(Icons.Filled.Home, Icons.Filled.Search, Icons.Filled.LibraryMusic)
    val cover: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier.clip(palette.artworkShape).background(palette.accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            DesktopIcon(Icons.Filled.MusicNote, null, Modifier.size(20.dp), tint = palette.accent)
        }
    }
    val preview = Modifier.fillMaxWidth().height(88.dp).clip(palette.artworkShape).background(palette.bg).padding(7.dp)
    CompositionLocalProvider(LocalDesktopPalette provides palette) {
        if (palette == DesktopPalette.NIGHT) {
            Row(preview, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(
                    Modifier.width(24.dp).fillMaxHeight().background(palette.rail),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    icons.forEach { DesktopIcon(it, null, Modifier.size(12.dp), tint = palette.accent) }
                }
                repeat(2) { cover(Modifier.weight(1f).fillMaxHeight()) }
            }
        } else {
            val bar: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth().height(22.dp).clip(palette.panelShape).background(palette.rail),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    icons.forEach { DesktopIcon(it, null, Modifier.size(14.dp), tint = palette.accent) }
                }
            }
            Column(preview, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (palette == DesktopPalette.OCEAN) bar()
                cover(Modifier.fillMaxWidth().weight(1f))
                if (palette == DesktopPalette.VIOLET) bar()
            }
        }
    }
}
