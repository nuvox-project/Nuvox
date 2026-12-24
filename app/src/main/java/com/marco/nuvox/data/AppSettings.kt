package com.marco.nuvox.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import com.marco.nuvox.player.AudioDiskCache
import com.marco.nuvox.player.PlaybackQueue
import com.marco.nuvox.util.PlatformLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Modifier
import java.util.concurrent.CopyOnWriteArrayList

data class GoogleAccountProfile(
    val id: String,
    val name: String,
    val email: String = "",
    val colorHex: Long = 0xFF1ED760,
    val photoUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

object AppSettings {

    enum class VideoOpenMode { ASK, AUDIO, VIDEO }

    enum class PlayerLayoutStyle(val label: String, val shortLabel: String) {
        CLASSIC("Clásico (Carátula centrada)", "Clásico"),
        FULLSCREEN_SPOTIFY("Pantalla completa (Inmersivo estilo Spotify)", "Spotify Inmersivo")
    }

    enum class StreamingQuality(val label: String) {
        HIGH("Alta (máxima disponible)"),
        NORMAL("Normal (128 kbps)"),
        DATA_SAVER("Ahorro de datos (64 kbps)")
    }

    private const val PREFS = "nuvox_settings"
    private const val ACCOUNTS_PREFS = "nuvox_accounts_store"

    private const val K_VIDEO_MODE = "video_open_mode"
    private const val K_MAX_VIDEO_HEIGHT = "max_video_height"
    private const val K_SKIP_SILENCE = "skip_silence"
    private const val K_SPEED = "playback_speed"
    private const val K_DEBUG_LOGS = "debug_logs"
    private const val K_RESUME_HEADPHONES = "resume_on_headphones"
    private const val K_AUTOPLAY = "autoplay"
    private const val K_GAPLESS = "gapless_playback"
    private const val K_CROSSFADE_SECONDS = "crossfade_seconds"
    private const val K_PODCAST_VIDEO_PREVIEW = "podcast_video_preview"
    private const val K_PODCAST_PREVIEW_METERED = "podcast_preview_on_metered"
    private const val K_INCOGNITO_MODE = "security_incognito_mode"

    private const val K_PLAYER_LAYOUT_STYLE = "player_layout_style"
    private const val K_CATALOG_COUNTRY = "catalog_country_code"
    private const val K_ACCENT_COLOR_HEX = "accent_color_hex"
    private const val K_PURE_BLACK_AMOLED = "pure_black_amoled"
    private const val K_SPONSORBLOCK_ENABLED = "sponsorblock_enabled"
    private const val K_ONBOARDING_COMPLETED = "onboarding_completed_v1"
    private const val K_HAS_SEEN_WELCOME_COVER = "has_seen_welcome_cover"
    private const val K_SHOW_WELCOME_ON_STARTUP = "show_welcome_on_startup"

    // Nuevas claves de apariencia, reproductor, letras, audio y privacidad
    private const val K_DYNAMIC_ARTWORK_COLOR = "dynamic_artwork_color"
    private const val K_ARTWORK_CORNER_RADIUS = "artwork_corner_radius_dp"
    private const val K_GRID_COLUMNS_MODE = "grid_columns_mode"
    private const val K_KEEP_SCREEN_ON_LYRICS = "keep_screen_on_lyrics"
    private const val K_LYRICS_FONT_SIZE = "lyrics_font_size_sp"
    private const val K_LYRICS_CENTERED = "lyrics_centered"
    private const val K_DEFAULT_LYRICS_OFFSET = "default_lyrics_offset_ms"
    private const val K_WIFI_QUALITY = "wifi_streaming_quality"
    private const val K_MOBILE_QUALITY = "mobile_streaming_quality"
    private const val K_VOLUME_NORMALIZATION = "volume_normalization"
    private const val K_AUDIO_CACHE_MAX_MB = "audio_cache_max_mb"
    private const val K_MAX_RECENT_SONGS = "max_recent_songs_shown"
    private const val K_SAVE_SEARCH_HISTORY = "save_search_history"

    private const val K_ACCOUNTS_JSON = "accounts_list_json"
    private const val K_ACTIVE_ACCOUNT_ID = "active_account_id"
    private const val K_SNAPSHOT_PREFIX = "session_snapshot_"
    private const val K_PENDING_NEW_ACCOUNT = "pending_new_account"
    private const val K_PREVIOUS_ACTIVE_ACCOUNT = "previous_active_account_id"

    private val ACCOUNT_COLORS = listOf(
        0xFF1ED760L,
        0xFF3B82F6L,
        0xFFA855F7L,
        0xFFF59E0BL,
        0xFFEC4899L,
        0xFF14B8A6L
    )

    val AVAILABLE_ACCENT_COLORS: List<Pair<Long, String>> = listOf(
        0xFF1ED760L to "Verde Nuvox",
        0xFF3B82F6L to "Azul Eléctrico",
        0xFFA855F7L to "Violeta Neón",
        0xFFFF4081L to "Rosa Intenso",
        0xFFF59E0BL to "Ámbar Dorado",
        0xFFFF5252L to "Rojo Coral",
        0xFF14B8A6L to "Turquesa Cyber",
        0xFF6366F1L to "Índigo Profundo",
        0xFFFF6D00L to "Naranja Solar",
        0xFFE5E7EBL to "Blanco Minimal"
    )

    const val DEFAULT_AUDIO_CACHE_MAX_MB = 512

    val AUDIO_CACHE_OPTIONS_MB: List<Pair<Int, String>> = listOf(
        0 to "Desactivada",
        128 to "128 MB",
        256 to "256 MB",
        512 to "512 MB (Recomendado)",
        1024 to "1 GB",
        2048 to "2 GB"
    )

    val AVAILABLE_COUNTRIES: List<Pair<String, String>> = listOf(
        "AR" to "Argentina (es-AR)",
        "UY" to "Uruguay (es-UY)",
        "CL" to "Chile (es-CL)",
        "CO" to "Colombia (es-CO)",
        "PE" to "Perú (es-PE)",
        "MX" to "México (es-MX)",
        "ES" to "España (es-ES)",
        "US" to "Estados Unidos / Global (en-US)",
        "BR" to "Brasil (pt-BR)"
    )

    private var prefs: SharedPreferences? = null

    // Scope propio para tareas de limpieza en segundo plano (historial local por perfil)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun clearGuestRecentsAsync(context: Context) {
        val appCtx = context.applicationContext
        ioScope.launch { runCatching { RecentsStore.clearGuestRecents(appCtx) } }
    }

    private var accountPrefs: SharedPreferences? = null
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val trackedSessionPrefNames = CopyOnWriteArrayList<String>()

    var videoOpenMode by mutableStateOf(VideoOpenMode.ASK)
        private set

    var maxVideoHeight by mutableIntStateOf(0)
        private set

    var skipSilence by mutableStateOf(false)
        private set

    var playbackSpeed by mutableFloatStateOf(1f)
        private set

    var debugLogs by mutableStateOf(false)
        private set

    var resumeOnHeadphones by mutableStateOf(false)
        private set

    var autoplay by mutableStateOf(true)
        private set

    var gaplessPlayback by mutableStateOf(true)
        private set

    var crossfadeSeconds by mutableIntStateOf(0)
        private set

    var podcastVideoPreview by mutableStateOf(true)
        private set

    var podcastPreviewOnMetered by mutableStateOf(false)
        private set

    var incognitoMode by mutableStateOf(false)
        private set

    var playerLayoutStyle by mutableStateOf(PlayerLayoutStyle.CLASSIC)
        private set

    var catalogCountry by mutableStateOf("AR")
        private set

    var accentColorHex by mutableLongStateOf(0xFF1ED760L)
        private set

    var pureBlackAmoled by mutableStateOf(false)
        private set

    var sponsorBlockEnabled by mutableStateOf(true)
        private set

    var dynamicArtworkColor by mutableStateOf(true)
        private set

    var artworkCornerRadiusDp by mutableIntStateOf(12)
        private set

    var gridColumnsMode by mutableIntStateOf(2)
        private set

    var keepScreenOnLyrics by mutableStateOf(false)
        private set

    var lyricsFontSizeSp by mutableIntStateOf(22)
        private set

    var lyricsCentered by mutableStateOf(false)
        private set

    var defaultLyricsOffsetMs by mutableLongStateOf(0L)
        private set

    var wifiStreamingQuality by mutableStateOf(StreamingQuality.HIGH)
        private set

    var mobileStreamingQuality by mutableStateOf(StreamingQuality.NORMAL)
        private set

    var volumeNormalization by mutableStateOf(false)
        private set

    var audioCacheMaxMb by mutableIntStateOf(DEFAULT_AUDIO_CACHE_MAX_MB)
        private set

    var maxRecentSongsShown by mutableIntStateOf(15)
        private set

    var saveSearchHistory by mutableStateOf(true)
        private set

    var hasCompletedOnboarding by mutableStateOf(true)
        private set

    var hasSeenWelcomeCover by mutableStateOf(false)
        private set

    var showWelcomeOnStartup by mutableStateOf(false)
        private set

    var welcomeCoverReplayRequested by mutableStateOf(false)
        private set

    val showOnboardingOverlay: Boolean
        get() = !hasCompletedOnboarding

    var googleAccounts by mutableStateOf<List<GoogleAccountProfile>>(emptyList())
        private set

    var activeAccountId by mutableStateOf<String?>(null)
        private set

    var hasPendingNewAccount by mutableStateOf(false)
        private set

    /** Cuenta que estaba activa antes de tocar "Agregar cuenta". */
    private var previousActiveAccountId: String? = null

    val activeAccount: GoogleAccountProfile?
        get() = googleAccounts.firstOrNull { it.id == activeAccountId }

    fun init(context: Context) {
        if (prefs != null) return

        val appCtx = context.applicationContext

        PlatformLog.sink = AndroidLogSink
        NuvoxLog.enabled = { debugLogs }
        YTMusicApi.sessionStorageFactory = { ctx ->
            val base = (ctx as? Context) ?: appCtx
            AndroidSessionStorage(SessionTrackingContext(base))
        }
        KeyValueStores.factory = { ctx, name -> AndroidKeyValueStore(ctx as Context, name) }

        val p = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        videoOpenMode = runCatching {
            VideoOpenMode.valueOf(p.getString(K_VIDEO_MODE, null) ?: VideoOpenMode.ASK.name)
        }.getOrDefault(VideoOpenMode.ASK)
        maxVideoHeight = p.getInt(K_MAX_VIDEO_HEIGHT, 0)
        skipSilence = p.getBoolean(K_SKIP_SILENCE, false)
        playbackSpeed = p.getFloat(K_SPEED, 1f)
        debugLogs = p.getBoolean(K_DEBUG_LOGS, false)
        resumeOnHeadphones = p.getBoolean(K_RESUME_HEADPHONES, false)
        autoplay = p.getBoolean(K_AUTOPLAY, true)
        gaplessPlayback = p.getBoolean(K_GAPLESS, true)
        crossfadeSeconds = p.getInt(K_CROSSFADE_SECONDS, 0).coerceIn(0, 12)
        podcastVideoPreview = p.getBoolean(K_PODCAST_VIDEO_PREVIEW, true)
        podcastPreviewOnMetered = p.getBoolean(K_PODCAST_PREVIEW_METERED, false)
        incognitoMode = p.getBoolean(K_INCOGNITO_MODE, false)

        playerLayoutStyle = runCatching {
            PlayerLayoutStyle.valueOf(
                p.getString(K_PLAYER_LAYOUT_STYLE, null) ?: PlayerLayoutStyle.CLASSIC.name
            )
        }.getOrDefault(PlayerLayoutStyle.CLASSIC)
        catalogCountry = catalogCountryCode(p.getString(K_CATALOG_COUNTRY, "AR").orEmpty())
        YTMusicApi.updateCatalogCountry(catalogCountry)
        accentColorHex = p.getLong(K_ACCENT_COLOR_HEX, 0xFF1ED760L)
        pureBlackAmoled = p.getBoolean(K_PURE_BLACK_AMOLED, false)
        sponsorBlockEnabled = p.getBoolean(K_SPONSORBLOCK_ENABLED, true)
        hasCompletedOnboarding = p.getBoolean(K_ONBOARDING_COMPLETED, false)
        hasSeenWelcomeCover = p.getBoolean(K_HAS_SEEN_WELCOME_COVER, false)
        showWelcomeOnStartup = p.getBoolean(K_SHOW_WELCOME_ON_STARTUP, false)

        dynamicArtworkColor = p.getBoolean(K_DYNAMIC_ARTWORK_COLOR, true)
        artworkCornerRadiusDp = p.getInt(K_ARTWORK_CORNER_RADIUS, 12)
        gridColumnsMode = p.getInt(K_GRID_COLUMNS_MODE, 2).coerceIn(2, 3)
        keepScreenOnLyrics = p.getBoolean(K_KEEP_SCREEN_ON_LYRICS, false)
        lyricsFontSizeSp = p.getInt(K_LYRICS_FONT_SIZE, 22).coerceIn(16, 32)
        lyricsCentered = p.getBoolean(K_LYRICS_CENTERED, false)
        defaultLyricsOffsetMs = p.getLong(K_DEFAULT_LYRICS_OFFSET, 0L)
        wifiStreamingQuality = runCatching {
            StreamingQuality.valueOf(p.getString(K_WIFI_QUALITY, null) ?: StreamingQuality.HIGH.name)
        }.getOrDefault(StreamingQuality.HIGH)
        mobileStreamingQuality = runCatching {
            StreamingQuality.valueOf(p.getString(K_MOBILE_QUALITY, null) ?: StreamingQuality.NORMAL.name)
        }.getOrDefault(StreamingQuality.NORMAL)
        volumeNormalization = p.getBoolean(K_VOLUME_NORMALIZATION, false)
        audioCacheMaxMb = p.getInt(K_AUDIO_CACHE_MAX_MB, DEFAULT_AUDIO_CACHE_MAX_MB).coerceIn(0, 4096)
        maxRecentSongsShown = p.getInt(K_MAX_RECENT_SONGS, 15).coerceIn(10, 50)
        saveSearchHistory = p.getBoolean(K_SAVE_SEARCH_HISTORY, true)

        val accP = appCtx.getSharedPreferences(ACCOUNTS_PREFS, Context.MODE_PRIVATE)
        accountPrefs = accP
        loadAccountsFromPrefs()
        syncAccountsState(appCtx)
        publishActiveProfile()
    }

    /** Avisa a :core qué perfil está activo, para aislar el historial local por cuenta. */
    private fun publishActiveProfile() {
        RecentsStore.setActiveProfile(activeAccountId)
    }

    private class SessionTrackingContext(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            if (!name.isNullOrBlank() && name != PREFS && name != ACCOUNTS_PREFS) {
                if (!trackedSessionPrefNames.contains(name)) {
                    trackedSessionPrefNames.add(name)
                }
            }
            return super.getSharedPreferences(name, mode)
        }
    }

    fun updateIncognitoMode(value: Boolean) {
        if (incognitoMode == value) return
        incognitoMode = value
        prefs?.edit()?.putBoolean(K_INCOGNITO_MODE, value)?.apply()
        notifyChanged()
    }

    fun updatePlayerLayoutStyle(value: PlayerLayoutStyle) {
        if (playerLayoutStyle == value) return
        playerLayoutStyle = value
        prefs?.edit()?.putString(K_PLAYER_LAYOUT_STYLE, value.name)?.apply()
        notifyChanged()
    }

    fun updateCatalogCountry(countryCode: String) {
        val clean = catalogCountryCode(countryCode)
        if (catalogCountry == clean) return
        catalogCountry = clean
        YTMusicApi.updateCatalogCountry(clean)
        prefs?.edit()?.putString(K_CATALOG_COUNTRY, clean)?.apply()
        notifyChanged()
    }

    fun updateAccentColorHex(hex: Long) {
        if (accentColorHex == hex) return
        accentColorHex = hex
        prefs?.edit()?.putLong(K_ACCENT_COLOR_HEX, hex)?.apply()
        notifyChanged()
    }

    fun updatePureBlackAmoled(value: Boolean) {
        if (pureBlackAmoled == value) return
        pureBlackAmoled = value
        prefs?.edit()?.putBoolean(K_PURE_BLACK_AMOLED, value)?.apply()
        notifyChanged()
    }

    fun updateSponsorBlockEnabled(value: Boolean) {
        if (sponsorBlockEnabled == value) return
        sponsorBlockEnabled = value
        prefs?.edit()?.putBoolean(K_SPONSORBLOCK_ENABLED, value)?.apply()
        notifyChanged()
    }

    fun updateDynamicArtworkColor(value: Boolean) {
        if (dynamicArtworkColor == value) return
        dynamicArtworkColor = value
        prefs?.edit()?.putBoolean(K_DYNAMIC_ARTWORK_COLOR, value)?.apply()
        notifyChanged()
    }

    fun updateArtworkCornerRadiusDp(value: Int) {
        if (artworkCornerRadiusDp == value) return
        artworkCornerRadiusDp = value
        prefs?.edit()?.putInt(K_ARTWORK_CORNER_RADIUS, value)?.apply()
        notifyChanged()
    }

    fun updateGridColumnsMode(value: Int) {
        val clamped = value.coerceIn(2, 3)
        if (gridColumnsMode == clamped) return
        gridColumnsMode = clamped
        prefs?.edit()?.putInt(K_GRID_COLUMNS_MODE, clamped)?.apply()
        notifyChanged()
    }

    fun updateKeepScreenOnLyrics(value: Boolean) {
        if (keepScreenOnLyrics == value) return
        keepScreenOnLyrics = value
        prefs?.edit()?.putBoolean(K_KEEP_SCREEN_ON_LYRICS, value)?.apply()
        notifyChanged()
    }

    fun updateLyricsFontSizeSp(value: Int) {
        val clamped = value.coerceIn(16, 32)
        if (lyricsFontSizeSp == clamped) return
        lyricsFontSizeSp = clamped
        prefs?.edit()?.putInt(K_LYRICS_FONT_SIZE, clamped)?.apply()
        notifyChanged()
    }

    fun updateLyricsCentered(value: Boolean) {
        if (lyricsCentered == value) return
        lyricsCentered = value
        prefs?.edit()?.putBoolean(K_LYRICS_CENTERED, value)?.apply()
        notifyChanged()
    }

    fun updateDefaultLyricsOffsetMs(value: Long) {
        if (defaultLyricsOffsetMs == value) return
        defaultLyricsOffsetMs = value
        prefs?.edit()?.putLong(K_DEFAULT_LYRICS_OFFSET, value)?.apply()
        notifyChanged()
    }

    fun updateWifiStreamingQuality(value: StreamingQuality) {
        if (wifiStreamingQuality == value) return
        wifiStreamingQuality = value
        prefs?.edit()?.putString(K_WIFI_QUALITY, value.name)?.apply()
        notifyChanged()
    }

    fun updateMobileStreamingQuality(value: StreamingQuality) {
        if (mobileStreamingQuality == value) return
        mobileStreamingQuality = value
        prefs?.edit()?.putString(K_MOBILE_QUALITY, value.name)?.apply()
        notifyChanged()
    }

    fun updateVolumeNormalization(value: Boolean) {
        if (volumeNormalization == value) return
        volumeNormalization = value
        prefs?.edit()?.putBoolean(K_VOLUME_NORMALIZATION, value)?.apply()
        notifyChanged()
    }

    fun updateMaxRecentSongsShown(value: Int) {
        val clamped = value.coerceIn(10, 50)
        if (maxRecentSongsShown == clamped) return
        maxRecentSongsShown = clamped
        prefs?.edit()?.putInt(K_MAX_RECENT_SONGS, clamped)?.apply()
        notifyChanged()
    }

    fun updateSaveSearchHistory(value: Boolean) {
        if (saveSearchHistory == value) return
        saveSearchHistory = value
        prefs?.edit()?.putBoolean(K_SAVE_SEARCH_HISTORY, value)?.apply()
        notifyChanged()
    }

    fun markOnboardingCompleted() {
        hasCompletedOnboarding = true
        prefs?.edit()?.putBoolean(K_ONBOARDING_COMPLETED, true)?.apply()
        notifyChanged()
    }

    fun completeOnboarding() {
        markOnboardingCompleted()
    }

    fun triggerOnboardingReplay() {
        hasCompletedOnboarding = false
        prefs?.edit()?.putBoolean(K_ONBOARDING_COMPLETED, false)?.apply()
        notifyChanged()
    }

    fun updateWelcomeCover(hasSeen: Boolean, showOnStartup: Boolean) {
        hasSeenWelcomeCover = hasSeen
        showWelcomeOnStartup = showOnStartup
        prefs?.edit()
            ?.putBoolean(K_HAS_SEEN_WELCOME_COVER, hasSeen)
            ?.putBoolean(K_SHOW_WELCOME_ON_STARTUP, showOnStartup)
            ?.apply()
        notifyChanged()
    }

    fun requestWelcomeCover() {
        welcomeCoverReplayRequested = true
    }

    fun consumeWelcomeCoverRequest() {
        welcomeCoverReplayRequested = false
    }

    fun syncAccountsState(context: Context) {
        val loggedIn = YTMusicApi.isLoggedIn()
        if (loggedIn) {
            if (hasPendingNewAccount) {
                // El login terminó (la cookie ya está guardada) pero la app se
                // cerró antes de registrar la cuenta. onLoginDetected() es el
                // único punto de creación.
                onLoginDetected(context)
                return
            }

            val activeId = activeAccountId
            if (activeId == null || googleAccounts.none { it.id == activeId }) {
                // Hay sesión de Google pero ninguna cuenta activa válida: la
                // registra onLoginDetected() (punto único de creación).
                onLoginDetected(context)
            } else if (!hasSnapshot(activeId)) {
                saveSessionSnapshot(context, activeId)
            }
        } else if (hasPendingNewAccount) {
            // Quedó un alta pendiente (se cerró la app en medio del login).
            // Si la sesión nueva sobrevivió, se registra; si no, se cancela y
            // se vuelve a la cuenta que estaba activa antes.
            runCatching { YTMusicApi.restoreSession(context.applicationContext) }
            if (YTMusicApi.isLoggedIn()) {
                onLoginDetected(context)
            } else {
                cancelPendingAddAccount(context)
            }
        } else {
            val currentId = activeAccountId
            if (currentId != null && hasSnapshot(currentId)) {
                val restored = restoreSessionSnapshot(context, currentId)
                if (!restored || !YTMusicApi.isLoggedIn()) {
                    activeAccountId = null
                    saveAccountsToPrefs()
                }
            } else if (currentId != null) {
                activeAccountId = null
                saveAccountsToPrefs()
            }
        }
    }

    /**
     * Persiste si hay un alta de cuenta en curso y cuál era la cuenta activa
     * antes de empezarla. Se guarda en disco para poder recuperar el estado
     * después de que Android mate el proceso durante el login.
     */
    private fun persistPendingAddState(pending: Boolean, previousId: String?) {
        hasPendingNewAccount = pending
        previousActiveAccountId = if (pending) previousId else null
        accountPrefs?.edit()
            ?.putBoolean(K_PENDING_NEW_ACCOUNT, pending)
            ?.putString(K_PREVIOUS_ACTIVE_ACCOUNT, if (pending) previousId else null)
            ?.commit()
    }

    fun prepareForAddAccount(context: Context) {
        val previousId = activeAccountId
        previousId?.let { currentId ->
            if (YTMusicApi.isLoggedIn()) {
                saveSessionSnapshot(context, currentId)
            }
        }

        // Cerrar la sesión ANTES de marcar el alta como pendiente: si el proceso
        // muere justo después, la próxima apertura no confunde la sesión vieja
        // con una cuenta nueva ni duplica la cuenta anterior.
        runCatching { YTMusicApi.logout(context) }
        clearWebViewCookies()

        persistPendingAddState(pending = true, previousId = previousId)
        activeAccountId = null
        saveAccountsToPrefs()
        notifyChanged()
    }

    /**
     * Se llama al cerrar la pantalla de login sin haber completado el alta.
     * Si el login sí terminó, registra la cuenta nueva; si no, descarta el
     * estado pendiente y restaura la cuenta que estaba activa antes.
     */
    fun cancelPendingAddAccount(context: Context) {
        if (!hasPendingNewAccount) return

        if (YTMusicApi.isLoggedIn()) {
            onLoginDetected(context)
            return
        }

        val previousId = previousActiveAccountId
        persistPendingAddState(pending = false, previousId = null)
        activeAccountId = null
        saveAccountsToPrefs()
        runCatching { YTMusicApi.logout(context) }
        clearWebViewCookies()

        if (previousId != null && googleAccounts.any { it.id == previousId }) {
            switchToAccount(context, previousId)
        } else {
            notifyChanged()
        }
    }

    /**
     * Nombre para una cuenta nueva. La primera es "Cuenta Principal" y las
     * siguientes "Cuenta 2", "Cuenta 3"... sin repetir nombres ya usados
     * (antes, al borrar cuentas, se volvía a generar "Cuenta 2").
     */
    private fun nextAccountName(): String {
        if (googleAccounts.isEmpty()) return "Cuenta Principal"
        val used = googleAccounts.map { it.name }.toSet()
        var n = 2
        while (used.contains("Cuenta $n")) n++
        return "Cuenta $n"
    }

    fun onLoginDetected(context: Context): GoogleAccountProfile? {
        if (!YTMusicApi.isLoggedIn()) return null

        val currentPhoto = YTMusicApi.getProfilePhotoUrl().orEmpty()
        if (hasPendingNewAccount || activeAccountId == null || googleAccounts.isEmpty()) {
            val newProfile = GoogleAccountProfile(
                id = "acc_${System.currentTimeMillis()}",
                name = nextAccountName(),
                email = "Tocá el lápiz para agregar tu correo o alias",
                colorHex = ACCOUNT_COLORS[googleAccounts.size % ACCOUNT_COLORS.size],
                photoUrl = currentPhoto
            )
            googleAccounts = googleAccounts + newProfile
            clearGuestRecentsAsync(context)
            activeAccountId = newProfile.id
            saveAccountsToPrefs()
            saveSessionSnapshot(context, newProfile.id)
            // Se limpia el estado pendiente al final: si el proceso muere antes,
            // el próximo arranque ve la sesión y vuelve a registrar la cuenta
            // (saveAccountsToPrefs ya dejó activeAccountId, así que load() lo
            // repara sin duplicar).
            persistPendingAddState(pending = false, previousId = null)
            notifyChanged()
            return newProfile
        } else {
            val activeId = activeAccountId!!
            if (currentPhoto.isNotBlank()) {
                updateAccountPhoto(activeId, currentPhoto)
            }
            saveSessionSnapshot(context, activeId)
            return null
        }
    }

    fun updateAccountPhoto(accountId: String, photoUrl: String) {
        if (photoUrl.isBlank()) return
        var changed = false
        googleAccounts = googleAccounts.map { acc ->
            if (acc.id == accountId && acc.photoUrl != photoUrl) {
                changed = true
                acc.copy(photoUrl = photoUrl)
            } else acc
        }
        if (changed) {
            saveAccountsToPrefs()
            notifyChanged()
        }
    }

    fun updateAccountPhoto(context: Context, accountId: String, photoUrl: String) {
        updateAccountPhoto(accountId, photoUrl)
    }

    fun switchToAccount(context: Context, targetAccountId: String): Boolean {
        val target = googleAccounts.firstOrNull { it.id == targetAccountId } ?: return false

        val currentId = activeAccountId
        if (currentId != null && currentId != targetAccountId && YTMusicApi.isLoggedIn()) {
            saveSessionSnapshot(context, currentId)
        }

        persistPendingAddState(pending = false, previousId = null)

        runCatching { YTMusicApi.logout(context) }
        clearWebViewCookies()

        val restored = restoreSessionSnapshot(context, target.id)
        val ok = restored && YTMusicApi.isLoggedIn()
        if (ok) {
            clearGuestRecentsAsync(context)
            activeAccountId = target.id
            if (target.photoUrl.isNotBlank()) {
                runCatching { YTMusicApi.cacheProfilePhotoUrl(context, target.photoUrl) }
            }
            saveAccountsToPrefs()
            notifyChanged()
        } else {
            // No dejar un activeAccountId apuntando a una cuenta cuya sesión
            // no se pudo restaurar: en el próximo arranque intentaría restaurar
            // una sesión vieja o mostraría la cuenta equivocada.
            activeAccountId = null
            saveAccountsToPrefs()
            runCatching { YTMusicApi.logout(context) }
            clearWebViewCookies()
            notifyChanged()
        }
        return ok
    }

    fun switchToGuestMode(context: Context) {
        activeAccountId?.let { currentId ->
            if (YTMusicApi.isLoggedIn()) {
                saveSessionSnapshot(context, currentId)
            }
        }
        persistPendingAddState(pending = false, previousId = null)
        clearGuestRecentsAsync(context)
        activeAccountId = null
        saveAccountsToPrefs()
        runCatching { YTMusicApi.logout(context) }
        clearWebViewCookies()
        notifyChanged()
    }

    fun updateAccountProfile(accountId: String, newName: String, newEmail: String) {
        val trimmedName = newName.trim().ifEmpty { "Cuenta de Google" }
        val trimmedEmail = newEmail.trim().ifEmpty { "Sesión de Google vinculada" }
        googleAccounts = googleAccounts.map { acc ->
            if (acc.id == accountId) {
                acc.copy(name = trimmedName, email = trimmedEmail)
            } else {
                acc
            }
        }
        saveAccountsToPrefs()
        notifyChanged()
    }

    fun removeAccount(context: Context, accountId: String) {
        val wasActive = (activeAccountId == accountId)

        // Importante: cortar la referencia ANTES de cambiar de cuenta. Si no,
        // switchToAccount() guardaba un snapshot de la cuenta que se estaba
        // borrando (y ese snapshot podía resucitar la sesión más adelante).
        if (wasActive) {
            activeAccountId = null
        }
        googleAccounts = googleAccounts.filterNot { it.id == accountId }
        // Una sola escritura síncrona: lista + borrado del snapshot. Si el
        // proceso muere a mitad, no queda una cuenta sin sesión ni un snapshot
        // huérfano capaz de resucitar la cuenta borrada.
        saveAccountsToPrefs(
            synchronous = true,
            removeKeys = listOf(K_SNAPSHOT_PREFIX + accountId)
        )
        val appCtx = context.applicationContext
        ioScope.launch { runCatching { RecentsStore.clearAccountRecents(appCtx, accountId) } }

        if (wasActive) {
            val nextAccount = googleAccounts.firstOrNull()
            if (nextAccount != null) {
                switchToAccount(context, nextAccount.id)
            } else {
                runCatching { YTMusicApi.logout(context) }
                clearWebViewCookies()
            }
        }
        notifyChanged()
    }

    private fun hasSnapshot(accountId: String): Boolean {
        val raw = accountPrefs?.getString(K_SNAPSHOT_PREFIX + accountId, null)
        return !raw.isNullOrBlank()
    }

    /**
     * Solo se respaldan preferencias de sesión (cookies, cuenta activa y las que
     * YTMusicApi pida expresamente a través de [SessionTrackingContext]).
     * Antes se recorrían TODOS los shared_prefs, lo que metía ajustes de UI,
     * widget y caché dentro del snapshot y hacía que restore() borrara datos
     * ajenos a la cuenta. Ver hallazgo S-07.
     */
    private fun discoverSessionPrefNames(): Set<String> {
        val names = LinkedHashSet<String>()
        names.add(YTMusicApi.PREFS_NAME)
        names.addAll(trackedSessionPrefNames)
        return names
    }

    fun saveSessionSnapshot(context: Context, accountId: String) {
        val root = JSONObject()

        val prefsObj = JSONObject()
        val prefNames = discoverSessionPrefNames()
        prefNames.forEach { prefName ->
            val sp = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val all = sp.all
            if (all.isNotEmpty()) {
                val entries = JSONObject()
                all.forEach { (k, v) ->
                    val entry = JSONObject()
                    when (v) {
                        is String -> {
                            entry.put("type", "string")
                            entry.put("value", AppSecurity.decrypt(v) ?: v)
                        }
                        is Boolean -> {
                            entry.put("type", "bool")
                            entry.put("value", v)
                        }
                        is Int -> {
                            entry.put("type", "int")
                            entry.put("value", v)
                        }
                        is Long -> {
                            entry.put("type", "long")
                            entry.put("value", v)
                        }
                        is Float -> {
                            entry.put("type", "float")
                            entry.put("value", v.toDouble())
                        }
                    }
                    if (entry.has("type")) {
                        entries.put(k, entry)
                    }
                }
                prefsObj.put(prefName, entries)
            }
        }
        root.put("prefs", prefsObj)

        val webViewCookie = runCatching {
            CookieManager.getInstance().getCookie("https://music.youtube.com")
        }.getOrNull().orEmpty()
        root.put("webview_cookie", webViewCookie)

        val apiFieldsObj = JSONObject()
        runCatching {
            val apiClass = YTMusicApi::class.java
            val instance = apiClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            apiClass.declaredFields.forEach { field ->
                val mods = field.modifiers
                if (!Modifier.isFinal(mods) && field.name != "INSTANCE" && field.name != "sessionStorageFactory") {
                    field.isAccessible = true
                    val target = if (Modifier.isStatic(mods)) null else instance
                    when (val v = field.get(target)) {
                        null -> {
                            val fObj = JSONObject()
                            fObj.put("type", "null")
                            apiFieldsObj.put(field.name, fObj)
                        }
                        is String -> {
                            val fObj = JSONObject()
                            fObj.put("type", "string")
                            fObj.put("value", v)
                            apiFieldsObj.put(field.name, fObj)
                        }
                        is Boolean -> {
                            val fObj = JSONObject()
                            fObj.put("type", "bool")
                            fObj.put("value", v)
                            apiFieldsObj.put(field.name, fObj)
                        }
                    }
                }
            }
        }
        root.put("api_fields", apiFieldsObj)

        val encryptedSnapshot = AppSecurity.encrypt(root.toString()) ?: return
        accountPrefs?.edit()?.putString(K_SNAPSHOT_PREFIX + accountId, encryptedSnapshot)?.apply()
    }

    private fun restoreSessionSnapshot(context: Context, accountId: String): Boolean {
        val rawStored = accountPrefs?.getString(K_SNAPSHOT_PREFIX + accountId, null) ?: return false
        val decryptedJson = AppSecurity.decrypt(rawStored) ?: return false

        return runCatching {
            val root = JSONObject(decryptedJson)

            val prefsObj = root.optJSONObject("prefs")
            if (prefsObj != null) {
                val keys = prefsObj.keys()
                while (keys.hasNext()) {
                    val prefName = keys.next()
                    val sp = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                    val editor = sp.edit().clear()
                    val entries = prefsObj.optJSONObject(prefName)
                    if (entries != null) {
                        val entryKeys = entries.keys()
                        while (entryKeys.hasNext()) {
                            val k = entryKeys.next()
                            val item = entries.optJSONObject(k) ?: continue
                            when (item.optString("type")) {
                                "string" -> {
                                    val plain = item.optString("value")
                                    AppSecurity.encrypt(plain)?.let { editor.putString(k, it) }
                                }
                                "bool" -> editor.putBoolean(k, item.optBoolean("value"))
                                "int" -> editor.putInt(k, item.optInt("value"))
                                "long" -> editor.putLong(k, item.optLong("value"))
                                "float" -> editor.putFloat(k, item.optDouble("value").toFloat())
                            }
                        }
                    }
                    editor.apply()
                }
            }

            val apiFieldsObj = root.optJSONObject("api_fields")
            if (apiFieldsObj != null) {
                runCatching {
                    val apiClass = YTMusicApi::class.java
                    val instance = apiClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
                    apiClass.declaredFields.forEach { field ->
                        if (apiFieldsObj.has(field.name)) {
                            field.isAccessible = true
                            val target = if (Modifier.isStatic(field.modifiers)) null else instance
                            val item = apiFieldsObj.optJSONObject(field.name)
                            if (item != null) {
                                when (item.optString("type")) {
                                    "null" -> field.set(target, null)
                                    "string" -> field.set(target, item.optString("value"))
                                    "bool" -> field.set(target, item.optBoolean("value"))
                                }
                            }
                        }
                    }
                }
            }

            val savedWebViewCookie = root.optString("webview_cookie", "")
            if (savedWebViewCookie.isNotBlank()) {
                runCatching {
                    val cm = CookieManager.getInstance()
                    savedWebViewCookie.split(";").forEach { part ->
                        val trimmed = part.trim()
                        if (trimmed.isNotBlank()) {
                            // getCookie() devuelve solo "name=value": al reponerlas hay que
                            // volver a marcar Secure/HttpOnly/SameSite o quedan más débiles
                            // que las originales (hallazgo S-06).
                            cm.setCookie(
                                "https://music.youtube.com",
                                "$trimmed; Path=/; Secure; HttpOnly; SameSite=Lax"
                            )
                        }
                    }
                    cm.flush()
                }
            }

            runCatching { YTMusicApi.restoreSession(context.applicationContext) }

            true
        }.getOrDefault(false)
    }

    private fun clearWebViewCookies() {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            // removeAllCookies es asíncrono: hay que esperar el callback antes de
            // flush() o la limpieza puede quedar solo en memoria (hallazgo S-20).
            cookieManager.removeAllCookies { cookieManager.flush() }
        }
    }

    private fun loadAccountsFromPrefs() {
        val p = accountPrefs ?: return
        activeAccountId = p.getString(K_ACTIVE_ACCOUNT_ID, null)

        val storedPending = p.getBoolean(K_PENDING_NEW_ACCOUNT, false)
        val storedPrevious = p.getString(K_PREVIOUS_ACTIVE_ACCOUNT, null)
        var pending = storedPending
        var previous = storedPrevious

        // Estado inconsistente: la app murió entre marcar el alta pendiente y
        // guardar activeAccountId = null. Como todavía hay una cuenta activa,
        // se descarta el alta y se restaura esa cuenta.
        if (pending && activeAccountId != null) {
            pending = false
            previous = null
        }
        if (!pending) previous = null

        hasPendingNewAccount = pending
        previousActiveAccountId = previous
        if (pending != storedPending || previous != storedPrevious) {
            p.edit()
                .putBoolean(K_PENDING_NEW_ACCOUNT, pending)
                .putString(K_PREVIOUS_ACTIVE_ACCOUNT, previous)
                .commit()
        }

        val rawStored = p.getString(K_ACCOUNTS_JSON, null)
        val raw = AppSecurity.decrypt(rawStored)
        if (raw.isNullOrBlank()) {
            googleAccounts = emptyList()
            return
        }
        val list = mutableListOf<GoogleAccountProfile>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    GoogleAccountProfile(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        email = obj.optString("email", ""),
                        colorHex = obj.optLong("colorHex", 0xFF1ED760L),
                        photoUrl = obj.optString("photoUrl", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }
        googleAccounts = list
    }

    private fun saveAccountsToPrefs(
        synchronous: Boolean = false,
        removeKeys: List<String> = emptyList()
    ) {
        publishActiveProfile()
        val p = accountPrefs ?: return
        val arr = JSONArray()
        googleAccounts.forEach { acc ->
            val obj = JSONObject().apply {
                put("id", acc.id)
                put("name", acc.name)
                put("email", acc.email)
                put("colorHex", acc.colorHex)
                put("photoUrl", acc.photoUrl)
                put("createdAt", acc.createdAt)
            }
            arr.put(obj)
        }
        val encryptedList = AppSecurity.encrypt(arr.toString()) ?: return
        val editor = p.edit()
            .putString(K_ACCOUNTS_JSON, encryptedList)
            .putString(K_ACTIVE_ACCOUNT_ID, activeAccountId)
        removeKeys.forEach { editor.remove(it) }
        if (synchronous) editor.commit() else editor.apply()
    }

    fun updateVideoOpenMode(value: VideoOpenMode) {
        videoOpenMode = value
        prefs?.edit()?.putString(K_VIDEO_MODE, value.name)?.apply()
        notifyChanged()
    }

    fun updateMaxVideoHeight(value: Int) {
        maxVideoHeight = value
        prefs?.edit()?.putInt(K_MAX_VIDEO_HEIGHT, value)?.apply()
        notifyChanged()
    }

    fun updateSkipSilence(value: Boolean) {
        skipSilence = value
        prefs?.edit()?.putBoolean(K_SKIP_SILENCE, value)?.apply()
        notifyChanged()
    }

    fun updatePlaybackSpeed(value: Float) {
        playbackSpeed = value
        prefs?.edit()?.putFloat(K_SPEED, value)?.apply()
        notifyChanged()
    }

    fun updateDebugLogs(value: Boolean) {
        debugLogs = value
        prefs?.edit()?.putBoolean(K_DEBUG_LOGS, value)?.apply()
        notifyChanged()
    }

    fun updateResumeOnHeadphones(value: Boolean) {
        resumeOnHeadphones = value
        prefs?.edit()?.putBoolean(K_RESUME_HEADPHONES, value)?.apply()
        notifyChanged()
    }

    fun updateAutoplay(value: Boolean) {
        if (autoplay == value) return
        autoplay = value
        prefs?.edit()?.putBoolean(K_AUTOPLAY, value)?.apply()
        runCatching { PlaybackQueue.setAutoplayEnabled(value) }
        notifyChanged()
    }

    fun updateGaplessPlayback(value: Boolean) {
        if (gaplessPlayback == value) return
        gaplessPlayback = value
        prefs?.edit()?.putBoolean(K_GAPLESS, value)?.apply()
        notifyChanged()
    }

    fun updateCrossfadeSeconds(value: Int) {
        val clamped = value.coerceIn(0, 12)
        if (crossfadeSeconds == clamped) return
        crossfadeSeconds = clamped
        prefs?.edit()?.putInt(K_CROSSFADE_SECONDS, clamped)?.apply()
        notifyChanged()
    }

    fun updatePodcastVideoPreview(value: Boolean) {
        if (podcastVideoPreview == value) return
        podcastVideoPreview = value
        prefs?.edit()?.putBoolean(K_PODCAST_VIDEO_PREVIEW, value)?.apply()
        notifyChanged()
    }

    fun updatePodcastPreviewOnMetered(value: Boolean) {
        if (podcastPreviewOnMetered == value) return
        podcastPreviewOnMetered = value
        prefs?.edit()?.putBoolean(K_PODCAST_PREVIEW_METERED, value)?.apply()
        notifyChanged()
    }

    fun updateAudioCacheMaxMb(value: Int) {
        val clamped = value.coerceIn(0, 4096)
        if (audioCacheMaxMb == clamped) return
        audioCacheMaxMb = clamped
        prefs?.edit()?.putInt(K_AUDIO_CACHE_MAX_MB, clamped)?.apply()
        AudioDiskCache.updateMaxSizeMb(clamped)
        notifyChanged()
    }

    fun addListener(listener: () -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    private fun notifyChanged() {
        publishActiveProfile()
        listeners.forEach { it() }
    }
}

@OptIn(UnstableApi::class)
object CacheTools {
    private var mediaCache: Cache? = null
    private var mediaCacheDir: File? = null

    fun register(cache: Cache, dir: File) {
        mediaCache = cache
        mediaCacheDir = dir
    }

    fun sizeBytes(context: Context): Long = dirSize(context.cacheDir)

    fun clear(context: Context) {
        mediaCache?.let { cache ->
            cache.keys.toList().forEach { key ->
                runCatching { cache.removeResource(key) }
            }
        }
        val keep = mediaCacheDir?.canonicalPath
        context.cacheDir.listFiles()?.forEach { f ->
            val path = runCatching { f.canonicalPath }.getOrNull() ?: return@forEach
            if (keep != null && (keep == path || keep.startsWith(path + File.separator))) {
                return@forEach
            }
            f.deleteRecursively()
        }
    }

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

