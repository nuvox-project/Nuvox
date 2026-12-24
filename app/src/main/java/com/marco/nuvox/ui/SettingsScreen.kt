package com.marco.nuvox.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marco.nuvox.BuildConfig
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.AppSettings.PlayerLayoutStyle
import com.marco.nuvox.data.AppSettings.StreamingQuality
import com.marco.nuvox.data.AppSettings.VideoOpenMode
import com.marco.nuvox.data.CacheTools
import com.marco.nuvox.data.EpisodeProgressStore
import com.marco.nuvox.data.GoogleAccountProfile
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SearchRecentsStore
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.formatBytes
import com.marco.nuvox.player.AudioDiskCache
import com.marco.nuvox.player.EqualizerSettingsSection
import com.marco.nuvox.player.SleepTimer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

private val CardColor = Color(0xFF1A1A1A)
private val CardBorderColor = Color(0xFF282828)
private val DividerColor = Color(0xFF262626)
private val SubtleText = Color(0xFFA7A7A7)
private val DangerColor = Color(0xFFFF5252)

private enum class ClearTarget { PLAYBACK, SEARCH, PROGRESS }

private enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    GENERAL_APPEARANCE(
        title = "Apariencia, Región y Estilo",
        subtitle = "Estilo de reproductor (Clásico/Spotify), colores, bordes, AMOLED, país e idioma",
        icon = Icons.Rounded.Palette
    ),
    PLAYBACK(
        title = "Reproducción, Audio y Letras",
        subtitle = "Calidad Wi-Fi/Datos, gapless, crossfade, SponsorBlock, letras y temporizador",
        icon = Icons.Rounded.PlayCircle
    ),
    EQUALIZER(
        title = "Ecualizador",
        subtitle = "Ajuste de bandas de frecuencia y perfiles de sonido",
        icon = Icons.Rounded.Equalizer
    ),
    VIDEO_PODCASTS(
        title = "Video y Podcasts",
        subtitle = "Modo de video, resolución máxima y vista previa de podcasts",
        icon = Icons.Rounded.Videocam
    ),
    BACKUP_STORAGE(
        title = "Copia de Seguridad y Almacenamiento",
        subtitle = "Exportar/importar biblioteca (.json) y limpieza de espacio en caché",
        icon = Icons.Rounded.Download
    ),
    PRIVACY(
        title = "Privacidad e Historial",
        subtitle = "Modo incógnito, cantidad de recientes, borrar historial y progreso",
        icon = Icons.Rounded.Security
    ),
    HELP_ABOUT(
        title = "Ayuda y Acerca de",
        subtitle = "Preguntas frecuentes, guía interactiva y versión",
        icon = Icons.Rounded.Info
    )
}

private val avatarBitmapCache = mutableMapOf<String, ImageBitmap>()

private fun sanitizeGoogleAvatarUrl(rawUrl: String): String {
    var clean = rawUrl
        .replace("\\u003d", "=")
        .replace("\\u0026", "&")
        .replace("\\/", "/")
        .replace("&amp;", "&")
        .trim('"', '\'', ' ')

    if (clean.startsWith("//")) {
        clean = "https:$clean"
    }

    return clean.replace(Regex("=s\\d+[^\"'\\s]*$"), "=s256-c")
}

suspend fun fetchProfilePhotoUrl(cookies: String, sapisidHash: String?): String? = withContext(Dispatchers.IO) {
    try {
        val url = URI.create("https://music.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false").toURL()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cookie", cookies)
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Origin", "https://music.youtube.com")
            if (!sapisidHash.isNullOrBlank()) {
                setRequestProperty("Authorization", "SAPISIDHASH $sapisidHash")
            }
        }

        val payload = """
            {
              "context": {
                "client": {
                  "clientName": "WEB_REMIX",
                  "clientVersion": "1.20260101.01.00"
                }
              }
            }
        """.trimIndent()

        conn.outputStream.use { it.write(payload.toByteArray()) }

        if (conn.responseCode == 200) {
            val response = conn.inputStream.bufferedReader().readText()
            val match = Regex("""https://yt3\.ggpht\.com/[^"\\\s]+|https://lh3\.googleusercontent\.com/[^"\\\s]+""")
                .find(response)
            if (match != null) {
                return@withContext sanitizeGoogleAvatarUrl(match.value)
            }
        }
    } catch (_: Exception) {}

    try {
        val url = URI.create("https://music.youtube.com/").toURL()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cookie", cookies)
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
        }
        if (conn.responseCode == 200) {
            val html = conn.inputStream.bufferedReader().readText()
            val match = Regex("""https:(?:\\/|/){2}(?:lh3\.googleusercontent\.com|yt3\.ggpht\.com)(?:\\/|/)[^"'\s\\]+""")
                .find(html)
            if (match != null) {
                return@withContext sanitizeGoogleAvatarUrl(match.value)
            }
        }
    } catch (_: Exception) {}

    null
}

suspend fun downloadAvatarBitmap(avatarUrl: String): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        val cleanUrl = sanitizeGoogleAvatarUrl(avatarUrl)
        synchronized(avatarBitmapCache) {
            avatarBitmapCache[cleanUrl]?.let { return@withContext it }
        }
        val conn = (URI.create(cleanUrl).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        }
        if (conn.responseCode in 200..299) {
            // Tope de 2 MB: los avatares de Google pesan mucho menos. Sin límite,
            // una respuesta enorme puede agotar la memoria (hallazgo S-10).
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    total += n
                    if (total > 2 * 1024 * 1024) return@withContext null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth !in 1..4096 || opts.outHeight !in 1..4096) return@withContext null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { bmp ->
                synchronized(avatarBitmapCache) {
                    avatarBitmapCache[cleanUrl] = bmp
                }
            }
        } else null
    } catch (e: Exception) {
        null
    }
}

private fun resolveCookiesAndSapisidHash(): Pair<String, String?> {
    // Antes se buscaba por reflexión un método getCookies()/getCookie()/cookies()
    // que no existe, así que siempre se dependía del cookie jar del WebView.
    // Desde el hardening ese jar se limpia después del login y la foto se perdía.
    val cookieFromApi = YTMusicApi.getSessionCookie()

    val cookieFromWebView = runCatching {
        CookieManager.getInstance().getCookie("https://music.youtube.com")
    }.getOrNull()

    val cookies = listOfNotNull(cookieFromApi, cookieFromWebView)
        .firstOrNull { it.isNotBlank() }
        .orEmpty()

    val sapisid = Regex("""(?:^|;\s*)(?:__Secure-3PAPISID|SAPISID)=([^;]+)""")
        .find(cookies)
        ?.groupValues
        ?.getOrNull(1)

    val sapisidHash = if (!sapisid.isNullOrBlank()) {
        runCatching {
            val timestamp = System.currentTimeMillis() / 1000
            val origin = "https://music.youtube.com"
            val input = "$timestamp $sapisid $origin"
            val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it) }
            "${timestamp}_$hex"
        }.getOrNull()
    } else null

    return cookies to sapisidHash
}

@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onLoginClick: () -> Unit,
    onClearPlaybackHistory: (() -> Unit)? = null,
    onSleepTimerClick: () -> Unit
) {
    val context = LocalContext.current
    var jamendoId by remember { mutableStateOf(com.marco.nuvox.player.PreviewFlacSource.clientId(context)) }
    var jamendoStatus by remember { mutableStateOf<String?>(null) }
    var checkingJamendo by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    AppSettings.init(context)

    val accent = Color(AppSettings.accentColorHex)
    val bgColor = if (AppSettings.pureBlackAmoled) Color.Black else Color(0xFF0E0E0E)

    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    var loggedIn by remember { mutableStateOf(YTMusicApi.isLoggedIn()) }
    val profilePhotoUrl by YTMusicApi.profilePhotoUrl.collectAsState()
    var resolvedPhotoUrl by remember { mutableStateOf(YTMusicApi.getProfilePhotoUrl()) }

    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var audioCacheBytes by remember { mutableStateOf<Long?>(null) }
    var cacheRefresh by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf<ClearTarget?>(null) }
    var showLyricsModels by remember { mutableStateOf(false) }

    var showAccountSwitcher by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<GoogleAccountProfile?>(null) }
    var accountToDelete by remember { mutableStateOf<GoogleAccountProfile?>(null) }

    var showFaqSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }

    val sleepTimerRemaining by SleepTimer.remainingMillis.collectAsState()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    val content = exportNuvoxBackupJson(context)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(context, "Copia de seguridad guardada", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "No se pudo exportar la copia", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val summary = importNuvoxBackupJson(context, raw)
                        Toast.makeText(context, summary, Toast.LENGTH_LONG).show()
                    }
                }.onFailure {
                    Toast.makeText(context, "Archivo de respaldo inválido", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        AppSettings.syncAccountsState(context)
        loggedIn = YTMusicApi.isLoggedIn()
        while (true) {
            val currentLoggedIn = YTMusicApi.isLoggedIn()
            if (currentLoggedIn != loggedIn || (currentLoggedIn && AppSettings.hasPendingNewAccount)) {
                if (currentLoggedIn) {
                    val createdProfile = AppSettings.onLoginDetected(context)
                    if (createdProfile != null) {
                        editingAccount = createdProfile
                    }
                }
                loggedIn = currentLoggedIn
            }
            delay(600L)
        }
    }

    LaunchedEffect(loggedIn, profilePhotoUrl, AppSettings.activeAccount?.id) {
        val activeId = AppSettings.activeAccount?.id
        if (!loggedIn) {
            resolvedPhotoUrl = null
        } else {
            val savedAccountPhoto = AppSettings.activeAccount?.photoUrl?.takeIf { it.isNotBlank() }
            val currentUrl = savedAccountPhoto ?: profilePhotoUrl ?: YTMusicApi.getProfilePhotoUrl()
            if (!currentUrl.isNullOrBlank()) {
                val clean = sanitizeGoogleAvatarUrl(currentUrl)
                resolvedPhotoUrl = clean
                if (activeId != null) AppSettings.updateAccountPhoto(activeId, clean)
            } else {
                val fetched = withContext(Dispatchers.IO) {
                    val (cookies, sapisidHash) = resolveCookiesAndSapisidHash()
                    val fromEndpoint = if (cookies.isNotBlank()) {
                        fetchProfilePhotoUrl(cookies, sapisidHash)
                    } else null

                    fromEndpoint ?: runCatching {
                        YTMusicApi.tryFetchProfilePhotoViaListAccounts()
                    }.getOrNull()
                }
                if (!fetched.isNullOrBlank()) {
                    val clean = sanitizeGoogleAvatarUrl(fetched)
                    YTMusicApi.cacheProfilePhotoUrl(context, clean)
                    resolvedPhotoUrl = clean
                    if (activeId != null) {
                        AppSettings.updateAccountPhoto(activeId, clean)
                        AppSettings.saveSessionSnapshot(context, activeId)
                    }
                }
            }
        }
    }

    LaunchedEffect(cacheRefresh, AppSettings.audioCacheMaxMb) {
        val (total, audioUsed) = withContext(Dispatchers.IO) {
            CacheTools.sizeBytes(context) to AudioDiskCache.usedBytes(context)
        }
        cacheBytes = total
        audioCacheBytes = audioUsed
    }

    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "2.7.3"
    }

    val accounts = AppSettings.googleAccounts
    val activeAccount = AppSettings.activeAccount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 12.dp)
    ) {
        // ---------- Cabecera dinámica (con margen superior respetando la barra de estado) ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (selectedCategory != null) {
                        selectedCategory = null
                    } else {
                        onBackClick()
                    }
                },
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(CardColor)
                    .border(1.dp, CardBorderColor, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = Color.White
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedCategory?.title ?: "Configuración",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = selectedCategory?.subtitle ?: "Personalizá cada detalle de tu experiencia en Nuvox",
                    color = SubtleText,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally { width -> width / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { width -> -width / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { width -> -width / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { width -> width / 3 } + fadeOut())
                }
            },
            modifier = Modifier.weight(1f),
            label = "SettingsCategoryTransition"
        ) { category ->
            if (category == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountHeroCard(
                        loggedIn = loggedIn,
                        activeAccount = activeAccount,
                        photoUrl = resolvedPhotoUrl,
                        totalAccounts = accounts.size,
                        accent = accent,
                        onCardClick = {
                            if (accounts.isEmpty() && !loggedIn) {
                                AppSettings.prepareForAddAccount(context)
                                onLoginClick()
                            } else {
                                showAccountSwitcher = true
                            }
                        },
                        onAddAnotherClick = {
                            AppSettings.prepareForAddAccount(context)
                            onLoginClick()
                        }
                    )

                    Spacer(Modifier.height(4.dp))

                    SettingsCategory.entries.forEach { item ->
                        SettingsCategoryTitleCard(
                            category = item,
                            accent = accent,
                            onClick = { selectedCategory = item }
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Nuvox Music v$versionName",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Hecho para disfrutar la música sin límites",
                            color = SubtleText.copy(alpha = 0.45f),
                            fontSize = 11.sp
                        )
                    }

                    Spacer(Modifier.height(90.dp))
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (category) {
                        SettingsCategory.GENERAL_APPEARANCE -> {
                            SettingsSectionTitle("Diseño del Reproductor")
                            SettingsGroupCard {
                                PlayerStyleVisualSelector(
                                    selectedStyle = AppSettings.playerLayoutStyle,
                                    accent = accent,
                                    onSelectStyle = { style ->
                                        AppSettings.updatePlayerLayoutStyle(style)
                                    }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.Style,
                                    title = "Modo de pantalla del reproductor",
                                    subtitle = "Cambiá entre carátula centrada o fondo inmersivo vertical",
                                    options = PlayerLayoutStyle.entries.map { it to it.label },
                                    selected = AppSettings.playerLayoutStyle,
                                    badgeOverride = AppSettings.playerLayoutStyle.shortLabel,
                                    accent = accent,
                                    onSelect = { AppSettings.updatePlayerLayoutStyle(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "Color dinámico según la carátula",
                                    subtitle = "Tiñe el fondo degradado del reproductor con el color del álbum",
                                    checked = AppSettings.dynamicArtworkColor,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateDynamicArtworkColor(it) }
                                )
                            }

                            SettingsSectionTitle("Tema, Colores e Interfaz")
                            SettingsGroupCard {
                                AccentColorSwatchSelector(
                                    selectedHex = AppSettings.accentColorHex,
                                    onSelectHex = { AppSettings.updateAccentColorHex(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.ColorLens,
                                    title = "Color de acento principal",
                                    subtitle = "Personalizá botones, indicadores y resaltados de Nuvox",
                                    options = AppSettings.AVAILABLE_ACCENT_COLORS,
                                    selected = AppSettings.accentColorHex,
                                    accent = accent,
                                    onSelect = { AppSettings.updateAccentColorHex(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.DarkMode,
                                    title = "Modo Negro Puro (AMOLED)",
                                    subtitle = "Usa fondo #000000 real para ahorrar batería en pantallas OLED",
                                    checked = AppSettings.pureBlackAmoled,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updatePureBlackAmoled(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.Album,
                                    title = "Bordes de las carátulas",
                                    subtitle = "Estilo de esquinas en portadas de canciones y álbumes",
                                    options = listOf(
                                        0 to "Cuadrado (0 dp)",
                                        8 to "Clásico (8 dp)",
                                        12 to "Redondeado (12 dp)",
                                        20 to "Suave (20 dp)"
                                    ),
                                    selected = AppSettings.artworkCornerRadiusDp,
                                    accent = accent,
                                    onSelect = { AppSettings.updateArtworkCornerRadiusDp(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.QueueMusic,
                                    title = "Densidad de grillas y tarjetas",
                                    subtitle = "Cantidad de columnas en listas de exploración",
                                    options = listOf(
                                        2 to "Estándar (2 columnas)",
                                        3 to "Compacto (3 columnas)"
                                    ),
                                    selected = AppSettings.gridColumnsMode,
                                    accent = accent,
                                    onSelect = { AppSettings.updateGridColumnsMode(it) }
                                )
                            }

                            SettingsSectionTitle("Región")
                            SettingsGroupCard {
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.Public,
                                    title = "País y Región del Catálogo",
                                    subtitle = "Define el país de Rankings, Tendencias, Podcasts y Novedades",
                                    options = AppSettings.AVAILABLE_COUNTRIES,
                                    selected = AppSettings.catalogCountry,
                                    accent = accent,
                                    onSelect = { countryCode ->
                                        AppSettings.updateCatalogCountry(countryCode)
                                        Toast.makeText(context, "Región cambiada a $countryCode", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        SettingsCategory.PLAYBACK -> {
                            SettingsSectionTitle("Flujo de Reproducción y Audio")
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.PlayCircle,
                                    title = "Reproducción automática (Autoplay)",
                                    subtitle = "Agrega canciones similares automáticamente al terminar la fila",
                                    checked = AppSettings.autoplay,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateAutoplay(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Shield,
                                    title = "SponsorBlock automático",
                                    subtitle = "Salta intros largas, silencios y patrocinios en videoclips",
                                    checked = AppSettings.sponsorBlockEnabled,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateSponsorBlockEnabled(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = "Reproducción sin pausas (Gapless)",
                                    subtitle = "Pre-carga la siguiente pista para cambios instantáneos",
                                    checked = AppSettings.gaplessPlayback,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateGaplessPlayback(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.SwapHoriz,
                                    title = "Fundido entre canciones (Crossfade)",
                                    subtitle = "Superpone suavemente el final de una canción con el inicio de la siguiente",
                                    options = listOf(
                                        0 to "Desactivado",
                                        2 to "2 s",
                                        4 to "4 s",
                                        6 to "6 s",
                                        8 to "8 s",
                                        10 to "10 s",
                                        12 to "12 s"
                                    ),
                                    selected = AppSettings.crossfadeSeconds,
                                    accent = accent,
                                    onSelect = { AppSettings.updateCrossfadeSeconds(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.HighQuality,
                                    title = "Calidad de audio en Wi-Fi",
                                    subtitle = "Tasa de bits preferida en redes sin medición",
                                    options = StreamingQuality.entries.map { it to it.label },
                                    selected = AppSettings.wifiStreamingQuality,
                                    accent = accent,
                                    onSelect = { AppSettings.updateWifiStreamingQuality(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.SignalCellularAlt,
                                    title = "Calidad de audio en Datos móviles",
                                    subtitle = "Preferencia para redes móviles o con medición",
                                    options = StreamingQuality.entries.map { it to it.label },
                                    selected = AppSettings.mobileStreamingQuality,
                                    accent = accent,
                                    onSelect = { AppSettings.updateMobileStreamingQuality(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Equalizer,
                                    title = "Normalización de volumen",
                                    subtitle = "Atenúa pistas fuertes cuando tienen metadatos ReplayGain",
                                    checked = AppSettings.volumeNormalization,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateVolumeNormalization(it) }
                                )
                            }

                            SettingsSectionTitle("Controles Inteligentes")
                            if (com.marco.nuvox.player.PreviewFlacSource.enabled) {
                                SettingsGroupCard {
                                    OutlinedTextField(
                                        value = jamendoId,
                                        onValueChange = { jamendoId = it; jamendoStatus = null },
                                        enabled = !checkingJamendo,
                                        singleLine = true,
                                        label = { Text("Client ID de Jamendo") },
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                    )
                                    TextButton(
                                        enabled = !checkingJamendo,
                                        onClick = {
                                            val id = jamendoId
                                            com.marco.nuvox.player.PreviewFlacSource.saveClientId(context, id)
                                            checkingJamendo = true
                                            coroutineScope.launch {
                                                try {
                                                    jamendoStatus = withContext(Dispatchers.IO) {
                                                        com.marco.nuvox.player.PreviewFlacSource.connectionStatus(id)
                                                    }
                                                } finally {
                                                    checkingJamendo = false
                                                }
                                            }
                                        }
                                    ) {
                                        Text(if (checkingJamendo) "Comprobando…" else "Guardar y comprobar")
                                    }
                                    jamendoStatus?.let { status ->
                                        Text(status, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                                    }
                                }
                            }
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Headphones,
                                    title = "Reanudar al conectar auriculares",
                                    subtitle = "Continúa la reproducción al conectar Bluetooth o cable",
                                    checked = AppSettings.resumeOnHeadphones,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateResumeOnHeadphones(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.VolumeOff,
                                    title = "Omitir silencios",
                                    subtitle = "Salta automáticamente los tramos mudos de una pista",
                                    checked = AppSettings.skipSilence,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateSkipSilence(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Velocidad de reproducción",
                                    subtitle = "Ajusta el ritmo del audio actual",
                                    options = listOf(0.75f, 1f, 1.25f, 1.5f, 2f).map { it to formatSpeed(it) },
                                    selected = AppSettings.playbackSpeed,
                                    accent = accent,
                                    onSelect = { AppSettings.updatePlaybackSpeed(it) }
                                )
                                SettingsDivider()

                                val isTimerActive = sleepTimerRemaining != null
                                val sleepTimerBadge = if (isTimerActive) {
                                    val totalSeconds = (sleepTimerRemaining!! / 1000).toInt()
                                    val mm = totalSeconds / 60
                                    val ss = totalSeconds % 60
                                    "%02d:%02d".format(mm, ss)
                                } else {
                                    "Apagado"
                                }

                                SettingsRow(
                                    icon = Icons.Rounded.Bedtime,
                                    title = "Temporizador para dormir",
                                    subtitle = if (isTimerActive) {
                                        "La reproducción se detendrá automáticamente"
                                    } else {
                                        "Detiene la música después del tiempo elegido"
                                    },
                                    badgeText = sleepTimerBadge,
                                    highlightIcon = isTimerActive,
                                    accent = accent,
                                    onClick = onSleepTimerClick
                                )
                            }

                            SettingsSectionTitle("Letras Sincronizadas (Lyrics)")
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Fullscreen,
                                    title = "Mantener pantalla encendida en Letras",
                                    subtitle = "Evita que el teléfono se bloquee mientras seguís la letra",
                                    checked = AppSettings.keepScreenOnLyrics,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateKeepScreenOnLyrics(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.MusicNote,
                                    title = "Tamaño de fuente de las letras",
                                    subtitle = "Ajusta el tamaño del texto en la pestaña Letra",
                                    options = listOf(
                                        18 to "Chico (18 sp)",
                                        22 to "Normal (22 sp)",
                                        26 to "Grande (26 sp)",
                                        30 to "Extra grande (30 sp)"
                                    ),
                                    selected = AppSettings.lyricsFontSizeSp,
                                    accent = accent,
                                    onSelect = { AppSettings.updateLyricsFontSizeSp(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Style,
                                    title = "Centrar texto de las letras",
                                    subtitle = "Alinea los versos al centro en lugar de a la izquierda",
                                    checked = AppSettings.lyricsCentered,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateLyricsCentered(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.FastForward,
                                    title = "Compensación base de letras",
                                    subtitle = "Adelanta o atrasa por defecto la sincronización de letras",
                                    options = listOf(
                                        -1000L to "-1.0 s (Atrasar)",
                                        -500L to "-0.5 s",
                                        0L to "0.0 s (Exacto)",
                                        350L to "+0.35 s (Recomendado)",
                                        500L to "+0.5 s (Adelantar)",
                                        1000L to "+1.0 s (Adelantar)"
                                    ),
                                    selected = AppSettings.defaultLyricsOffsetMs,
                                    accent = accent,
                                    onSelect = { AppSettings.updateDefaultLyricsOffsetMs(it) }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.Download,
                                    title = "Modelos de traducción",
                                    subtitle = "Consultá y eliminá los modelos descargados",
                                    accent = accent,
                                    onClick = { showLyricsModels = true }
                                )
                            }
                        }

                        SettingsCategory.EQUALIZER -> {
                            SettingsGroupCard {
                                CompositionLocalProvider(LocalContentColor provides Color.White) {
                                    EqualizerSettingsSection()
                                }
                            }
                        }

                        SettingsCategory.VIDEO_PODCASTS -> {
                            SettingsSectionTitle("Reproducción de Video")
                            SettingsGroupCard {
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.Videocam,
                                    title = "Al abrir un tema con video",
                                    subtitle = "Comportamiento predeterminado del reproductor",
                                    options = listOf(
                                        VideoOpenMode.ASK to "Preguntar",
                                        VideoOpenMode.AUDIO to "Solo audio",
                                        VideoOpenMode.VIDEO to "Ver video"
                                    ),
                                    selected = AppSettings.videoOpenMode,
                                    accent = accent,
                                    onSelect = { AppSettings.updateVideoOpenMode(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.HighQuality,
                                    title = "Calidad máxima de video",
                                    subtitle = "Controla el consumo de datos en reproducción de videoclips",
                                    options = listOf(
                                        0 to "Auto (720p)",
                                        1080 to "Full HD (1080p)",
                                        720 to "HD (720p)",
                                        480 to "Estándar (480p)",
                                        360 to "Ahorro (360p)"
                                    ),
                                    selected = AppSettings.maxVideoHeight,
                                    accent = accent,
                                    onSelect = { AppSettings.updateMaxVideoHeight(it) }
                                )
                            }

                            SettingsSectionTitle("Podcasts")
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Podcasts,
                                    title = "Vista previa en video de podcasts",
                                    subtitle = "Muestra clips animados en la tarjeta destacada de podcasts",
                                    checked = AppSettings.podcastVideoPreview,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updatePodcastVideoPreview(it) }
                                )
                                AnimatedVisibility(
                                    visible = AppSettings.podcastVideoPreview,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    Column {
                                        SettingsDivider()
                                        SettingsSwitchRow(
                                            icon = Icons.Rounded.SignalCellularAlt,
                                            title = "Vista previa con datos móviles",
                                            subtitle = "Reproduce la vista previa aunque la red sea medida",
                                            checked = AppSettings.podcastPreviewOnMetered,
                                            accent = accent,
                                            onCheckedChange = { AppSettings.updatePodcastPreviewOnMetered(it) }
                                        )
                                    }
                                }
                            }
                        }

                        SettingsCategory.BACKUP_STORAGE -> {
                            SettingsSectionTitle("Copia de Seguridad")
                            SettingsGroupCard {
                                SettingsRow(
                                    icon = Icons.Rounded.Download,
                                    title = "Exportar copia de seguridad (.json)",
                                    subtitle = "Guarda tus playlists, favoritos, artistas, podcasts e historial",
                                    highlightIcon = true,
                                    accent = accent,
                                    onClick = {
                                        exportBackupLauncher.launch("nuvox_backup_${System.currentTimeMillis() / 1000}.json")
                                    }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.RestorePage,
                                    title = "Restaurar copia de seguridad (.json)",
                                    subtitle = "Importa un archivo de respaldo de Nuvox en este dispositivo",
                                    accent = accent,
                                    onClick = {
                                        importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                    }
                                )
                            }

                            SettingsSectionTitle("Almacenamiento Local")
                            SettingsGroupCard {
                                val audioUsedLabel = audioCacheBytes?.let { formatBytes(it) } ?: "0 B"
                                val audioCacheSubtitle = if (AppSettings.audioCacheMaxMb <= 0) {
                                    "Desactivada: las canciones online siempre se leen directo de la red"
                                } else {
                                    "Reproduce al instante temas ya escuchados sin gastar datos (usado: $audioUsedLabel)"
                                }
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = "Caché inteligente de audio",
                                    subtitle = audioCacheSubtitle,
                                    options = AppSettings.AUDIO_CACHE_OPTIONS_MB,
                                    selected = AppSettings.audioCacheMaxMb,
                                    accent = accent,
                                    onSelect = {
                                        AppSettings.updateAudioCacheMaxMb(it)
                                        cacheRefresh++
                                    }
                                )
                                SettingsDivider()
                                val cacheLabel = cacheBytes?.let { formatBytes(it) } ?: "Calculando..."
                                SettingsRow(
                                    icon = Icons.Rounded.Storage,
                                    title = "Liberar espacio en caché",
                                    subtitle = "Elimina archivos temporales de imágenes y audio sin borrar tus listas",
                                    badgeText = cacheLabel,
                                    accent = accent,
                                    onClick = {
                                        CacheTools.clear(context)
                                        cacheRefresh++
                                        Toast.makeText(context, "Caché liberada correctamente", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        SettingsCategory.PRIVACY -> {
                            SettingsSectionTitle("Privacidad y Recientes")
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "Sesión privada (Modo Incógnito)",
                                    subtitle = "Escuchá música sin guardar historial de reproducción ni búsquedas",
                                    checked = AppSettings.incognitoMode,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateIncognitoMode(it) }
                                )
                                SettingsDivider()
                                SettingsChoiceRow(
                                    icon = Icons.Rounded.History,
                                    title = "Canciones recientes visibles",
                                    subtitle = "Cantidad máxima de temas recientes en Inicio y Búsqueda",
                                    options = listOf(
                                        10 to "10 canciones",
                                        15 to "15 canciones (Doble)",
                                        25 to "25 canciones",
                                        50 to "50 canciones"
                                    ),
                                    selected = AppSettings.maxRecentSongsShown,
                                    accent = accent,
                                    onSelect = { AppSettings.updateMaxRecentSongsShown(it) }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Search,
                                    title = "Guardar historial de búsqueda",
                                    subtitle = "Recuerda las canciones reproducidas desde el buscador",
                                    checked = AppSettings.saveSearchHistory,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateSaveSearchHistory(it) }
                                )
                            }

                            SettingsSectionTitle("Limpieza de Historial")
                            SettingsGroupCard {
                                SettingsRow(
                                    icon = Icons.Rounded.History,
                                    title = "Borrar historial de reproducción",
                                    subtitle = "Elimina la lista de canciones escuchadas recientemente en esta cuenta",
                                    accent = accent,
                                    onClick = { confirmClear = ClearTarget.PLAYBACK }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.Search,
                                    title = "Borrar recientes de búsqueda",
                                    subtitle = "Limpia las canciones recientes mostradas en el buscador",
                                    accent = accent,
                                    onClick = { confirmClear = ClearTarget.SEARCH }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.Delete,
                                    title = "Borrar progreso de episodios",
                                    subtitle = "Reinicia el avance guardado en podcasts y episodios largos",
                                    accent = accent,
                                    onClick = { confirmClear = ClearTarget.PROGRESS }
                                )
                            }
                        }

                        SettingsCategory.HELP_ABOUT -> {
                            SettingsGroupCard {
                                SettingsRow(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "Ver portada de presentación",
                                    subtitle = "Muestra la bienvenida de Nuvox y la opción de inicio",
                                    accent = accent,
                                    onClick = {
                                        AppSettings.requestWelcomeCover()
                                        onBackClick()
                                    }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = "Repetir guía interactiva (Pop-ups)",
                                    subtitle = "Vuelve a mostrar el recorrido de bienvenida paso a paso",
                                    accent = accent,
                                    onClick = {
                                        AppSettings.triggerOnboardingReplay()
                                        onBackClick()
                                    }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.HelpOutline,
                                    title = "Preguntas frecuentes (FAQ)",
                                    subtitle = "Guía rápida de todas las funciones de Nuvox",
                                    accent = accent,
                                    onClick = { showFaqSheet = true }
                                )
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.Info,
                                    title = "Acerca de Nuvox e Info del dispositivo",
                                    subtitle = "Sesiones protegidas con AES-256 • Tocar para más detalles",
                                    badgeText = "v${BuildConfig.VERSION_NAME}",
                                    accent = accent,
                                    onClick = { showAboutSheet = true }
                                )
                                SettingsDivider()
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.BugReport,
                                    title = "Logs de depuración",
                                    subtitle = "Activa mensajes de diagnóstico en Logcat",
                                    checked = AppSettings.debugLogs,
                                    accent = accent,
                                    onCheckedChange = { AppSettings.updateDebugLogs(it) }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }

    if (showAccountSwitcher) {
        AccountSwitcherDialog(
            accounts = accounts,
            activeAccountId = if (loggedIn) activeAccount?.id else null,
            activeAccountPhotoUrl = resolvedPhotoUrl,
            accent = accent,
            onSelectAccount = { selected ->
                val ok = AppSettings.switchToAccount(context, selected.id)
                loggedIn = YTMusicApi.isLoggedIn()
                resolvedPhotoUrl = selected.photoUrl.takeIf { it.isNotBlank() }
                    ?: YTMusicApi.getProfilePhotoUrl()?.let { sanitizeGoogleAvatarUrl(it) }
                showAccountSwitcher = false
                if (ok) {
                    Toast.makeText(context, "Cambiaste a ${selected.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        context,
                        "La sesión de ${selected.name} expiró. Iniciá sesión nuevamente.",
                        Toast.LENGTH_LONG
                    ).show()
                    onLoginClick()
                }
            },
            onAddAccount = {
                showAccountSwitcher = false
                AppSettings.prepareForAddAccount(context)
                loggedIn = false
                onLoginClick()
            },
            onEditAccount = { acc -> editingAccount = acc },
            onDeleteAccount = { acc -> accountToDelete = acc },
            onUseWithoutAccount = {
                AppSettings.switchToGuestMode(context)
                loggedIn = false
                resolvedPhotoUrl = null
                showAccountSwitcher = false
                Toast.makeText(context, "Modo sin cuenta activado", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAccountSwitcher = false }
        )
    }

    editingAccount?.let { acc ->
        EditAccountDialog(
            account = acc,
            accent = accent,
            onSave = { newName, newEmail ->
                AppSettings.updateAccountProfile(acc.id, newName, newEmail)
                editingAccount = null
                Toast.makeText(context, "Perfil actualizado", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { editingAccount = null }
        )
    }

    accountToDelete?.let { acc ->
        ConfirmDialog(
            title = "¿Eliminar ${acc.name}?",
            text = "Se quitará esta cuenta de Nuvox y se borrarán sus credenciales guardadas.",
            confirmLabel = "Eliminar cuenta",
            isDestructive = true,
            accent = accent,
            onConfirm = {
                AppSettings.removeAccount(context, acc.id)
                loggedIn = YTMusicApi.isLoggedIn()
                resolvedPhotoUrl = YTMusicApi.getProfilePhotoUrl()?.let { sanitizeGoogleAvatarUrl(it) }
                accountToDelete = null
                Toast.makeText(context, "Cuenta eliminada", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { accountToDelete = null }
        )
    }

    confirmClear?.let { target ->
        val dialogTitle = when (target) {
            ClearTarget.PLAYBACK -> "¿Borrar historial de reproducción?"
            ClearTarget.SEARCH -> "¿Borrar recientes de búsqueda?"
            ClearTarget.PROGRESS -> "¿Borrar progreso de episodios?"
        }
        val dialogText = when (target) {
            ClearTarget.PROGRESS ->
                "Se borrará el avance de todos los episodios guardados. Esta acción no se puede deshacer."
            ClearTarget.SEARCH -> "Se eliminarán las canciones recientes del buscador de este perfil."
            ClearTarget.PLAYBACK -> "Se eliminarán las canciones recientes guardadas en el perfil actual. Esta acción no se puede deshacer."
        }

        ConfirmDialog(
            title = dialogTitle,
            text = dialogText,
            confirmLabel = "Borrar",
            isDestructive = true,
            accent = accent,
            onConfirm = {
                coroutineScope.launch {
                    when (target) {
                        ClearTarget.PLAYBACK -> {
                            runCatching { RecentsStore.clearRecents(context) }
                            onClearPlaybackHistory?.invoke()
                        }
                        ClearTarget.SEARCH -> {
                            try {
                                SearchRecentsStore.clearRecents(context)
                            } catch (_: java.io.IOException) {
                                Toast.makeText(context, "No se pudieron borrar los recientes de búsqueda", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                        }
                        ClearTarget.PROGRESS -> {
                            EpisodeProgressStore.clearAll(context)
                        }
                    }
                    Toast.makeText(context, "Datos borrados correctamente", Toast.LENGTH_SHORT).show()
                }
                confirmClear = null
            },
            onDismiss = { confirmClear = null }
        )
    }

    if (showLyricsModels) {
        LyricsModelsDialog(onDismiss = { showLyricsModels = false })
    }

    if (showFaqSheet) {
        NuvoxFaqBottomSheet(
            onStartInteractiveTour = {
                showFaqSheet = false
                AppSettings.triggerOnboardingReplay()
                onBackClick()
            },
            onDismiss = { showFaqSheet = false }
        )
    }

    if (showAboutSheet) {
        NuvoxAboutBottomSheet(onDismiss = { showAboutSheet = false })
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = SubtleText,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
private fun PlayerStyleVisualSelector(
    selectedStyle: PlayerLayoutStyle,
    accent: Color,
    onSelectStyle: (PlayerLayoutStyle) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = "Vista previa del estilo de reproductor",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Tocá una tarjeta para cambiar cómo se ve el reproductor en vertical",
            color = SubtleText,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tarjeta 1: Clásico
            val isClassic = selectedStyle == PlayerLayoutStyle.CLASSIC
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isClassic) accent.copy(alpha = 0.12f) else Color(0xFF141414))
                    .border(
                        width = if (isClassic) 2.dp else 1.dp,
                        color = if (isClassic) accent else CardBorderColor,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectStyle(PlayerLayoutStyle.CLASSIC) }
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Mockup vertical clásico
                Column(
                    modifier = Modifier
                        .width(86.dp)
                        .height(138.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF283830), Color(0xFF121212))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                    // Carátula cuadrada centrada
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF383838)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(accent)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isClassic) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = "Clásico",
                        color = if (isClassic) accent else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Carátula centrada",
                    color = SubtleText,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Tarjeta 2: Pantalla completa inmersiva (Spotify)
            val isSpotify = selectedStyle == PlayerLayoutStyle.FULLSCREEN_SPOTIFY
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSpotify) accent.copy(alpha = 0.12f) else Color(0xFF141414))
                    .border(
                        width = if (isSpotify) 2.dp else 1.dp,
                        color = if (isSpotify) accent else CardBorderColor,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectStyle(PlayerLayoutStyle.FULLSCREEN_SPOTIFY) }
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Mockup vertical pantalla completa estilo Spotify
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(138.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.55f),
                                    Color(0xFF1E3228),
                                    Color(0xFF0D0D0D)
                                )
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.28f),
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.Center)
                    )
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White.copy(alpha = 0.85f))
                            )
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White)
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(accent)
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSpotify) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = "Inmersivo",
                        color = if (isSpotify) accent else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Pantalla completa Spotify",
                    color = SubtleText,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AccentColorSwatchSelector(
    selectedHex: Long,
    onSelectHex: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = "Paleta rápida de color",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppSettings.AVAILABLE_ACCENT_COLORS.forEach { (hex, label) ->
                val isSelected = hex == selectedHex
                val swatchColor = Color(hex)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.Black.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                        .clickable { onSelectHex(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = label,
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryTitleCard(
    category: SettingsCategory,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardColor)
            .border(1.dp, CardBorderColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = category.icon, active = true, accent = accent)

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = category.subtitle,
                color = SubtleText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Rounded.KeyboardArrowRight,
            contentDescription = "Entrar a ${category.title}",
            tint = SubtleText,
            modifier = Modifier.size(24.dp)
        )
    }
}

private fun formatSpeed(v: Float): String =
    if (v == v.toInt().toFloat()) "${v.toInt()}x" else "${v}x"

@Composable
private fun AccountHeroCard(
    loggedIn: Boolean,
    activeAccount: GoogleAccountProfile?,
    photoUrl: String?,
    totalAccounts: Int,
    accent: Color,
    onCardClick: () -> Unit,
    onAddAnotherClick: () -> Unit
) {
    val gradientColors = if (loggedIn) {
        listOf(Color(0xFF133320), CardColor)
    } else {
        listOf(Color(0xFF232323), Color(0xFF181818))
    }

    val borderColor = if (loggedIn) accent.copy(alpha = 0.35f) else CardBorderColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(gradientColors))
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCardClick() }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loggedIn && (activeAccount != null || !photoUrl.isNullOrBlank())) {
                AccountAvatar(
                    name = activeAccount?.name ?: "Google",
                    colorHex = activeAccount?.colorHex ?: AppSettings.accentColorHex,
                    sizeDp = 52,
                    photoUrl = activeAccount?.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            loggedIn && activeAccount != null -> activeAccount.name
                            loggedIn -> "Cuenta conectada"
                            totalAccounts > 0 -> "Modo sin cuenta"
                            else -> "Iniciar sesión con Google"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (loggedIn) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "ACTIVA",
                                color = accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        loggedIn && activeAccount != null && activeAccount.email.isNotBlank() ->
                            activeAccount.email
                        loggedIn ->
                            "Recomendaciones y biblioteca sincronizadas"
                        totalAccounts > 0 ->
                            "Tenés $totalAccounts ${if (totalAccounts == 1) "cuenta guardada" else "cuentas guardadas"}. Tocá para activar una."
                        else ->
                            "Conectá una o varias cuentas de Google para personalizar Nuvox."
                    },
                    color = SubtleText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (loggedIn) accent else SubtleText
            )
        }

        if (loggedIn || totalAccounts > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCardClick() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = SubtleText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (totalAccounts > 1) {
                            "Cambiar cuenta ($totalAccounts)"
                        } else {
                            "Gestionar cuentas"
                        },
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .clickable { onAddAnotherClick() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Agregar cuenta",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(
    name: String,
    colorHex: Long,
    sizeDp: Int,
    photoUrl: String? = null
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "G"
    val color = Color(colorHex)
    val cleanUrl = remember(photoUrl) { photoUrl?.takeIf { it.isNotBlank() }?.let { sanitizeGoogleAvatarUrl(it) } }
    var bitmap by remember(cleanUrl) {
        mutableStateOf(cleanUrl?.let { synchronized(avatarBitmapCache) { avatarBitmapCache[it] } })
    }

    LaunchedEffect(cleanUrl) {
        if (cleanUrl != null && bitmap == null) {
            bitmap = downloadAvatarBitmap(cleanUrl)
        }
    }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.22f))
            .border(1.5.dp, color.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = "Foto de perfil de $name",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(
                text = initial,
                color = color,
                fontSize = (sizeDp * 0.42f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AccountSwitcherDialog(
    accounts: List<GoogleAccountProfile>,
    activeAccountId: String?,
    activeAccountPhotoUrl: String? = null,
    accent: Color,
    onSelectAccount: (GoogleAccountProfile) -> Unit,
    onAddAccount: () -> Unit,
    onEditAccount: (GoogleAccountProfile) -> Unit,
    onDeleteAccount: (GoogleAccountProfile) -> Unit,
    onUseWithoutAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = "Cuentas de Google",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tocá una cuenta para cambiar tu sesión al instante",
                    color = SubtleText,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acc ->
                    val isActive = acc.id == activeAccountId
                    val avatarUrl = acc.photoUrl.takeIf { it.isNotBlank() }
                        ?: if (isActive) activeAccountPhotoUrl else null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isActive) accent.copy(alpha = 0.12f)
                                else Color.White.copy(alpha = 0.04f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isActive) accent.copy(alpha = 0.45f) else CardBorderColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                if (!isActive) {
                                    onSelectAccount(acc)
                                } else {
                                    onDismiss()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccountAvatar(
                            name = acc.name,
                            colorHex = acc.colorHex,
                            sizeDp = 40,
                            photoUrl = avatarUrl
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = acc.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isActive) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Activa",
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Text(
                                text = acc.email.ifBlank {
                                    if (isActive) "En uso actualmente" else "Tocá para activar"
                                },
                                color = if (isActive) accent else SubtleText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onEditAccount(acc) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Editar nombre",
                                tint = SubtleText,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteAccount(acc) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Eliminar cuenta",
                                tint = DangerColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .clickable { onAddAccount() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Agregar otra cuenta de Google",
                        color = accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (activeAccountId != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .clickable { onUseWithoutAccount() }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = SubtleText,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Usar sin cuenta (Modo Invitado)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Desactiva la sesión actual sin borrar tus cuentas guardadas",
                                color = SubtleText,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = SubtleText, fontWeight = FontWeight.Medium)
            }
        }
    )
}

@Composable
private fun EditAccountDialog(
    account: GoogleAccountProfile,
    accent: Color,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(account) { mutableStateOf(account.name) }
    var email by remember(account) {
        mutableStateOf(
            if (account.email.startsWith("Sesión") || account.email.startsWith("Tocá")) ""
            else account.email
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Identificar cuenta",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Asignale un nombre y tu correo para distinguirla rápido en el selector de cuentas.",
                    color = SubtleText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre o alias (ej. Personal, Trabajo)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = CardBorderColor,
                        focusedLabelColor = accent,
                        unfocusedLabelColor = SubtleText,
                        cursorColor = accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Correo o nota (opcional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = CardBorderColor,
                        focusedLabelColor = accent,
                        unfocusedLabelColor = SubtleText,
                        cursorColor = accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, email) }) {
                Text("Guardar", color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = SubtleText)
            }
        }
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardColor)
            .border(1.dp, CardBorderColor, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 64.dp, end = 16.dp)
            .height(1.dp)
            .background(DividerColor)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    highlightIcon: Boolean = false,
    showChevron: Boolean = true,
    accent: Color,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, active = highlightIcon, accent = accent)

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = SubtleText,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        if (badgeText != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = 135.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (highlightIcon) accent.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.07f)
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = badgeText,
                    color = if (highlightIcon) accent else Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (onClick != null && showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = SubtleText,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, active = checked, accent = accent)

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = SubtleText,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        Spacer(Modifier.width(12.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accent,
                uncheckedThumbColor = SubtleText,
                uncheckedTrackColor = Color(0xFF333333),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun <T> SettingsChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: T,
    badgeOverride: String? = null,
    accent: Color,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val selectedLabel = badgeOverride ?: (options.firstOrNull { it.first == selected }?.second ?: "")

    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        badgeText = selectedLabel,
        accent = accent,
        onClick = { open = true }
    )

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = CardColor,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    options.forEach { (value, label) ->
                        val isSelected = value == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) accent.copy(alpha = 0.12f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    onSelect(value)
                                    open = false
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelect(value)
                                    open = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = accent,
                                    unselectedColor = SubtleText
                                )
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                color = if (isSelected) accent else Color.White,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text("Cerrar", color = SubtleText, fontWeight = FontWeight.Medium)
                }
            }
        )
    }
}

@Composable
private fun IconBadge(
    icon: ImageVector,
    active: Boolean = false,
    accent: Color
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (active) accent.copy(alpha = 0.16f)
                else Color.White.copy(alpha = 0.06f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accent else Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    accent: Color,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = text,
                color = SubtleText,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (isDestructive) DangerColor else accent,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = SubtleText)
            }
        }
    )
}
