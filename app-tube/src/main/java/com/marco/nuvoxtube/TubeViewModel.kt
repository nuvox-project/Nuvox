package com.marco.nuvoxtube

import android.app.Application
import android.os.Environment
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.marco.nuvox.data.DownloadsStore
import android.content.Context
import com.marco.nuvox.data.OkHttpDownloaderImpl
import com.marco.nuvox.data.YTMusicApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import java.util.UUID
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

enum class FeedMode { HOME, SHORTS, SUBSCRIPTIONS, LIBRARY }

/** Sección visible dentro de la pestaña Biblioteca. */
enum class LibrarySection { LIKED, HISTORY, DOWNLOADS, WATCH_LATER }

data class TubeAccountUiState(
    val isLoggedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val profile: TubeAccountProfile? = null,
    val accounts: List<SavedTubeAccount> = emptyList(),
    val activeAccountId: String? = null,
    val lastSyncSummary: String? = null,
    val error: String? = null
)

data class FeedUiState(
    val items: List<TubeVideo> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedChip: String = "Todo",
    val query: String = "",
    val mode: FeedMode = FeedMode.HOME,
    val librarySection: LibrarySection = LibrarySection.LIKED
)

/**
 * Carga el feed real de YouTube con NewPipeExtractor (`YouTubeSearchApi`) y
 * expone las acciones locales (suscripciones y "Me gusta").
 *
 * - "Todo" combina suscripciones, intereses recientes y descubrimiento rotativo.
 * - Cada pastilla usa el buscador general de YouTube (o un kiosco oficial).
 * - Suscripciones y Biblioteca leen la persistencia local de [TubePrefs].
 */
class TubeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = TubePrefs(application)
    private val shortsGenerator = TubeShortsFeedGenerator(application)

    private val _state = MutableStateFlow(FeedUiState())
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    private val _isLoadingMoreShorts = MutableStateFlow(false)
    val isLoadingMoreShorts: StateFlow<Boolean> = _isLoadingMoreShorts.asStateFlow()
    private var loadMoreShortsJob: Job? = null

    private val _externalLink = MutableStateFlow<TubeLinkRequest?>(null)
    internal val externalLink = _externalLink.asStateFlow()

    internal fun receiveExternalLink(request: TubeLinkRequest) {
        _externalLink.value = request
    }

    internal fun isCurrentExternalLink(request: TubeLinkRequest) = _externalLink.value === request

    internal fun finishExternalLink(request: TubeLinkRequest) {
        if (isCurrentExternalLink(request)) _externalLink.value = null
    }

    private val _subscriptions = MutableStateFlow(prefs.subscriptions())
    val subscriptions: StateFlow<List<TubeSubscription>> = _subscriptions.asStateFlow()

    private val _likedIds = MutableStateFlow(prefs.likedVideos().map { it.id }.toSet())
    val likedIds: StateFlow<Set<String>> = _likedIds.asStateFlow()
    private val _watchLaterIds = MutableStateFlow(prefs.watchLater().map { it.id }.toSet())
    val watchLaterIds: StateFlow<Set<String>> = _watchLaterIds.asStateFlow()

    private val accountPrefs = application.getSharedPreferences("nuvox_tube_account", Context.MODE_PRIVATE)
    private val accountStore = TubeAccountStore(application)

    private val _accounts = MutableStateFlow<List<SavedTubeAccount>>(emptyList())
    val accounts: StateFlow<List<SavedTubeAccount>> = _accounts.asStateFlow()

    private val _activeAccountId = MutableStateFlow<String?>(null)
    val activeAccountId: StateFlow<String?> = _activeAccountId.asStateFlow()

    private val _accountState = MutableStateFlow(TubeAccountUiState())
    val accountState: StateFlow<TubeAccountUiState> = _accountState.asStateFlow()

    private val _showLogin = MutableStateFlow(false)
    val showLogin: StateFlow<Boolean> = _showLogin.asStateFlow()

    private var syncJob: Job? = null

    private fun initializeAccounts() {
        if (YTMusicApi.sessionStorageFactory == null) {
            YTMusicApi.sessionStorageFactory = { ctx -> TubeSessionStorage(ctx as Context) }
            YTMusicApi.restoreSession(getApplication())
        }
        val legacyCookie = YTMusicApi.getSessionCookie()
        val legacyName = accountPrefs.getString("name", null)
        val legacyHandle = accountPrefs.getString("handle", null)
        val legacyPhoto = accountPrefs.getString("photo", null).orEmpty()
            .ifBlank { YTMusicApi.getProfilePhotoUrl().orEmpty() }

        val savedAccounts = accountStore.migrateLegacySessionIfNeeded(
            legacyCookie = legacyCookie,
            legacyName = legacyName,
            legacyHandle = legacyHandle,
            legacyPhotoUrl = legacyPhoto
        )
        val active = accountStore.getActiveAccount()
            ?: savedAccounts.firstOrNull()?.also { accountStore.setActiveAccountId(it.id) }

        _accounts.value = savedAccounts
        _activeAccountId.value = active?.id

        if (active != null) {
            if (YTMusicApi.getSessionCookie() != active.cookie) {
                YTMusicApi.loginWithCookie(getApplication(), active.cookie)
            }
            YTMusicApi.cacheProfilePhotoUrl(getApplication(), active.photoUrl)
            persistLegacyAccountMetadata(active)
            _accountState.value = TubeAccountUiState(
                isLoggedIn = true,
                profile = active.toProfile(),
                accounts = savedAccounts,
                activeAccountId = active.id
            )
        } else {
            _accountState.value = TubeAccountUiState(
                isLoggedIn = false,
                accounts = savedAccounts,
                activeAccountId = null
            )
        }
    }

    private fun persistLegacyAccountMetadata(account: SavedTubeAccount) {
        accountPrefs.edit()
            .putString("name", account.name)
            .putString("handle", account.handle)
            .putString("photo", account.photoUrl)
            .apply()
    }

    fun openLogin() {
        _showLogin.value = true
    }

    fun closeLogin() {
        _showLogin.value = false
    }

    fun onLoginCompleted() {
        _showLogin.value = false
        val cookie = YTMusicApi.getSessionCookie()?.trim().orEmpty()
        if (cookie.isEmpty()) return

        val provisional = SavedTubeAccount(
            id = UUID.randomUUID().toString(),
            name = TubeAccountStore.DEFAULT_ACCOUNT_NAME,
            cookie = cookie
        )
        val updatedAccounts = accountStore.upsertAccount(provisional, makeActive = true)
        val active = accountStore.getActiveAccount() ?: updatedAccounts.last()

        YTMusicApi.cacheProfilePhotoUrl(getApplication(), active.photoUrl)
        persistLegacyAccountMetadata(active)

        _accounts.value = updatedAccounts
        _activeAccountId.value = active.id
        _accountState.value = TubeAccountUiState(
            isLoggedIn = true,
            isSyncing = false,
            profile = active.toProfile(),
            accounts = updatedAccounts,
            activeAccountId = active.id,
            lastSyncSummary = null,
            error = null
        )

        synchronized(cache) { cache.clear() }
        shortsGenerator.invalidateSubscriptionDeck()
        reloadCurrent()
        syncAccount(silent = false)
    }

    fun switchAccount(accountId: String) {
        val target = accountStore.findById(accountId) ?: return
        if (_activeAccountId.value == target.id &&
            _accountState.value.isLoggedIn &&
            YTMusicApi.getSessionCookie() == target.cookie
        ) {
            return
        }
        activateAccount(target)
    }

    private fun activateAccount(target: SavedTubeAccount) {
        syncJob?.cancel()
        accountStore.setActiveAccountId(target.id)
        YTMusicApi.loginWithCookie(getApplication(), target.cookie)
        YTMusicApi.cacheProfilePhotoUrl(getApplication(), target.photoUrl)
        persistLegacyAccountMetadata(target)

        val allAccounts = accountStore.getAccounts()
        _accounts.value = allAccounts
        _activeAccountId.value = target.id
        _accountState.value = TubeAccountUiState(
            isLoggedIn = true,
            isSyncing = false,
            profile = target.toProfile(),
            accounts = allAccounts,
            activeAccountId = target.id,
            lastSyncSummary = null,
            error = null
        )

        synchronized(cache) { cache.clear() }
        shortsGenerator.invalidateSubscriptionDeck()
        reloadCurrent()
        syncAccount(silent = false)
    }

    fun removeAccount(accountId: String) {
        val wasActive = accountStore.getActiveAccountId() == accountId
        val remaining = accountStore.removeAccount(accountId)

        if (remaining.isEmpty()) {
            syncJob?.cancel()
            accountStore.setActiveAccountId(null)
            YTMusicApi.logout(getApplication())
            accountPrefs.edit().clear().apply()
            _accounts.value = emptyList()
            _activeAccountId.value = null
            _accountState.value = TubeAccountUiState(
                isLoggedIn = false,
                accounts = emptyList(),
                activeAccountId = null
            )
            synchronized(cache) { cache.clear() }
            reloadCurrent()
        } else if (wasActive) {
            val next = accountStore.getActiveAccount() ?: remaining.first()
            activateAccount(next)
        } else {
            val currentActiveId = accountStore.getActiveAccountId()
            _accounts.value = remaining
            _activeAccountId.value = currentActiveId
            _accountState.update { state ->
                state.copy(
                    accounts = remaining,
                    activeAccountId = currentActiveId
                )
            }
        }
    }

    fun syncAccount(silent: Boolean = false) {
        val activeAccount = accountStore.getActiveAccount()
        val cookie = activeAccount?.cookie?.takeIf { it.isNotBlank() }
            ?: YTMusicApi.getSessionCookie()?.takeIf { it.isNotBlank() }
        if (cookie.isNullOrBlank()) {
            val saved = accountStore.getAccounts()
            _accounts.value = saved
            _activeAccountId.value = null
            _accountState.value = TubeAccountUiState(
                isLoggedIn = false,
                accounts = saved,
                activeAccountId = null
            )
            return
        }
        val targetAccountId = activeAccount?.id
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _accountState.update {
                it.copy(
                    isLoggedIn = true,
                    isSyncing = true,
                    accounts = accountStore.getAccounts(),
                    activeAccountId = accountStore.getActiveAccountId(),
                    error = null
                )
            }
            val result = runCatching { YouTubeAccountApi.syncAll(cookie) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            currentCoroutineContext().ensureActive()
            if (YTMusicApi.getSessionCookie() != cookie) return@launch

            if (result == null) {
                _accountState.update {
                    it.copy(
                        isSyncing = false,
                        error = if (silent) null else "No se pudo sincronizar. Revisá tu conexión."
                    )
                }
                return@launch
            }

            var updatedAccounts = accountStore.getAccounts()
            var resolvedActive = accountStore.getActiveAccount()

            result.profile?.let { profile ->
                updatedAccounts = accountStore.upsertAccount(
                    SavedTubeAccount(
                        id = targetAccountId ?: UUID.randomUUID().toString(),
                        name = profile.name,
                        handle = profile.handle,
                        photoUrl = profile.photoUrl,
                        cookie = cookie
                    ),
                    makeActive = true
                )
                resolvedActive = accountStore.getActiveAccount()
                resolvedActive?.let(::persistLegacyAccountMetadata)
                if (profile.photoUrl.isNotBlank()) {
                    YTMusicApi.cacheProfilePhotoUrl(getApplication(), profile.photoUrl)
                }
            }

            _accounts.value = updatedAccounts
            _activeAccountId.value = resolvedActive?.id

            withContext(Dispatchers.IO) {
                result.subscriptions?.let { prefs.mergeSubscriptions(it) }
                result.liked?.let { prefs.mergeLikedVideos(it) }
                result.watchLater?.let { prefs.mergeWatchLater(it) }
                result.history?.let { prefs.mergeHistory(it) }
            }

            _subscriptions.value = prefs.subscriptions()
            _likedIds.value = prefs.likedVideos().map { it.id }.toSet()
            _watchLaterIds.value = prefs.watchLater().map { it.id }.toSet()
            shortsGenerator.invalidateSubscriptionDeck()

            val summary = result.syncError ?: run {
                buildList {
                    result.subscriptions?.takeIf { it.isNotEmpty() }?.let { add("${it.size} canales") }
                    result.liked?.takeIf { it.isNotEmpty() }?.let { add("${it.size} Me gusta") }
                    result.watchLater?.takeIf { it.isNotEmpty() }?.let { add("${it.size} Ver más tarde") }
                    result.history?.takeIf { it.isNotEmpty() }?.let { add("${it.size} historial") }
                }.joinToString(" · ").ifBlank { "Cuenta sincronizada" }
            }

            _accountState.update { current ->
                current.copy(
                    isLoggedIn = true,
                    isSyncing = false,
                    profile = resolvedActive?.toProfile() ?: result.profile ?: current.profile,
                    accounts = updatedAccounts,
                    activeAccountId = resolvedActive?.id,
                    lastSyncSummary = summary,
                    error = if (silent) null else result.syncError
                )
            }

            synchronized(cache) { cache.clear() }
            val mode = _state.value.mode
            if (mode == FeedMode.SUBSCRIPTIONS || mode == FeedMode.LIBRARY || (!silent && mode == FeedMode.HOME)) {
                reloadCurrent()
            }
        }
    }

    fun logout() {
        val currentId = accountStore.getActiveAccountId()
        if (currentId != null) {
            removeAccount(currentId)
        } else {
            syncJob?.cancel()
            YTMusicApi.logout(getApplication())
            accountPrefs.edit().clear().apply()
            _accounts.value = emptyList()
            _activeAccountId.value = null
            _accountState.value = TubeAccountUiState(isLoggedIn = false)
            synchronized(cache) { cache.clear() }
            reloadCurrent()
        }
    }

    private val downloads = DownloadsStore.getDownloads(application)
    val downloadedVariants: StateFlow<Set<String>> = downloads
        .map { list ->
            list.filter { File(it.localPath).isFile }
                .map { tubeDownloadWorkName(it.videoId, !it.isVideo) }.toSet()
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private var loadJob: Job? = null

    private val cache = object : LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean = size > 48
    }

    init {
        initializeAccounts()
        if (_accountState.value.isLoggedIn) syncAccount(silent = true)
        viewModelScope.launch(Dispatchers.IO) {
            val root = application.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(application.filesDir, "music")
            val directory = File(root, "NuvoxTube")
            try {
                for (download in downloads.first()) {
                    download.legacyTubeSibling(directory)?.let { DownloadsStore.restoreDownload(application, it) }
                }
                // Publicamos en Music/NuvoxTube o Movies/NuvoxTube las descargas existentes que aún solo estaban en Android/data
                for (download in downloads.first()) {
                    val localFile = File(download.localPath)
                    if (localFile.isFile) {
                        publishTubeMediaToPublicStorage(application, localFile, isVideo = download.isVideo)
                    }
                }
                // Limpiamos archivos temporales .part huérfanos de sesiones interrumpidas (> 2 horas)
                val staleCutoff = System.currentTimeMillis() - 2L * 60 * 60 * 1000
                directory.listFiles { f -> f.isFile && f.name.endsWith(".part") && f.lastModified() < staleCutoff }
                    ?.forEach { runCatching { it.delete() } }
            } catch (e: IOException) {
                android.util.Log.w("NuvoxTube", "No se pudieron recuperar las variantes anteriores", e)
            }
        }
        viewModelScope.launch {
            downloads.collect { records ->
                _state.update { state ->
                    if (state.mode == FeedMode.LIBRARY && state.librarySection == LibrarySection.DOWNLOADS) {
                        val downloaded = records.map { it.toTubeVideo() }
                        state.copy(items = downloaded, error = if (downloaded.isEmpty()) EMPTY_DOWNLOADS else null)
                    } else state
                }
            }
        }
    }

    fun ensureLoaded() {
        if (_state.value.items.isEmpty() && !_state.value.isLoading) {
            loadChip("Todo")
        }
    }

    fun loadChip(chip: String) {
        load(query = "", chip = chip, mode = FeedMode.HOME)
    }

    fun search(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            loadChip("Todo")
        } else {
            load(query = clean, chip = _state.value.selectedChip, mode = FeedMode.HOME)
        }
    }

    fun setMode(mode: FeedMode) {
        val current = _state.value
        when (mode) {
            FeedMode.HOME -> load("", current.selectedChip, mode)
            FeedMode.SHORTS -> load("", _state.value.selectedChip, mode)
            FeedMode.SUBSCRIPTIONS -> load("", _state.value.selectedChip, mode)
            FeedMode.LIBRARY -> load("", _state.value.selectedChip, mode, current.librarySection)
        }
    }

    /** Cambia entre "Me gusta" e "Historial" dentro de Biblioteca. */
    fun showLibrarySection(section: LibrarySection) {
        if (_state.value.librarySection == section && _state.value.mode == FeedMode.LIBRARY) return
        load("", _state.value.selectedChip, FeedMode.LIBRARY, section)
    }

    fun clearHistory() {
        prefs.clearHistory()
        if (_state.value.mode == FeedMode.LIBRARY && _state.value.librarySection == LibrarySection.HISTORY) {
            reloadCurrent()
        }
    }

    fun deleteDownload(video: TubeVideo) {
        viewModelScope.launch {
            val item = downloads.first().find { it.videoId == video.id && it.localPath == video.localPath }
            if (item != null) {
                deleteTubePublicMedia(getApplication(), item)
                if (!DownloadsStore.deleteDownloadedFile(getApplication(), item)) {
                    android.widget.Toast.makeText(getApplication(), "No se pudo eliminar la descarga", android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
            }
            if (_state.value.mode == FeedMode.LIBRARY && _state.value.librarySection == LibrarySection.DOWNLOADS) {
                reloadCurrent()
            }
        }
    }

    fun refresh() = retry()

    fun retry() {
        val current = _state.value
        synchronized(cache) { cache.clear() }
        load(current.query, current.selectedChip, current.mode, current.librarySection)
    }

    /** Registra el video en el historial local (se llama al empezar a verlo). */
    fun recordPlayed(video: TubeVideo) {
        if (!TubeSettings(getApplication()).pauseHistory) prefs.recordHistory(video)
        if (video.isShortForm || _state.value.mode == FeedMode.SHORTS) {
            shortsGenerator.markSeen(video.id)
        }
    }

    internal fun markShortSeen(video: TubeVideo) {
        shortsGenerator.markSeen(video.id)
    }

    // --- Acciones locales ---

    /** Devuelve `true` si el canal quedó suscripto. */
    fun toggleSubscription(video: TubeVideo): Boolean {
        val subscribed = prefs.toggleSubscription(video)
        _subscriptions.value = prefs.subscriptions()
        shortsGenerator.invalidateSubscriptionDeck()
        if (_state.value.mode == FeedMode.SUBSCRIPTIONS) reloadCurrent()
        return subscribed
    }

    fun unsubscribe(subscription: TubeSubscription) {
        prefs.unsubscribe(subscription)
        _subscriptions.value = prefs.subscriptions()
        shortsGenerator.invalidateSubscriptionDeck()
        if (_state.value.mode == FeedMode.SUBSCRIPTIONS) {
            _state.update { it.copy(items = it.items.filterNot(subscription::matches)) }
            reloadCurrent()
        }
    }

    /** Devuelve `true` si el video quedó marcado con "Me gusta". */
    fun toggleLike(video: TubeVideo): Boolean {
        val liked = prefs.toggleLike(video)
        _likedIds.value = prefs.likedVideos().map { it.id }.toSet()
        if (_state.value.mode == FeedMode.LIBRARY) reloadCurrent()
        return liked
    }

    fun toggleWatchLater(video: TubeVideo) {
        prefs.toggleWatchLater(video)
        _watchLaterIds.value = prefs.watchLater().map { it.id }.toSet()
        if (_state.value.mode == FeedMode.LIBRARY && _state.value.librarySection == LibrarySection.WATCH_LATER) {
            reloadCurrent()
        }
    }

    // --- Carga ---

    private fun reloadCurrent() {
        val current = _state.value
        load(current.query, current.selectedChip, current.mode, current.librarySection)
    }

    private fun load(
        query: String,
        chip: String,
        mode: FeedMode,
        librarySection: LibrarySection = _state.value.librarySection
    ) {
        loadJob?.cancel()
        loadMoreShortsJob?.cancel()
        _isLoadingMoreShorts.value = false
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                items = if (it.mode == mode && it.librarySection == librarySection) it.items else emptyList(),
                selectedChip = chip,
                query = query,
                mode = mode,
                librarySection = librarySection
            )
        }
        loadJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    Result.success(fetch(query = query, chip = chip, mode = mode, section = librarySection))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            val showDownloads = mode == FeedMode.LIBRARY && librarySection == LibrarySection.DOWNLOADS
            val items = outcome.getOrNull().orEmpty().distinctBy { if (showDownloads) it.localPath else it.id }
            val failed = outcome.isFailure

            android.util.Log.d(
                "NuvoxTubeFeed",
                "mode=$mode chip=$chip query=\"$query\" -> ${items.size} videos" +
                    items.firstOrNull()?.let { " (1º: ${it.title})" }.orEmpty()
            )

            if (failed) {
                YouTubeSearchApi.logError("feed $mode/$chip", outcome.exceptionOrNull()!!)
            }

            _state.update {
                it.copy(
                    items = items,
                    isLoading = false,
                    error = when {
                        items.isNotEmpty() -> null
                        failed -> "No se pudieron cargar los videos. Revisá tu conexión."
                        mode == FeedMode.SUBSCRIPTIONS ->
                            "Todavía no seguís ningún canal. Suscribite desde un video para ver sus novedades acá."
                        mode == FeedMode.LIBRARY ->
                            when (librarySection) {
                                LibrarySection.HISTORY -> "Todavía no viste ningún video."
                                LibrarySection.LIKED -> "Todavía no marcaste ningún video con \"Me gusta\"."
                                LibrarySection.DOWNLOADS -> EMPTY_DOWNLOADS
                                LibrarySection.WATCH_LATER -> "Todavía no guardaste videos para ver más tarde."
                            }
                        mode == FeedMode.SHORTS ->
                            "No encontramos Shorts disponibles."
                        query.isNotBlank() ->
                            "No encontramos resultados para \"$query\"."
                        else -> "No hay videos para esta categoría."
                    }
                )
            }
        }
    }

    private suspend fun fetch(
        query: String,
        chip: String,
        mode: FeedMode,
        section: LibrarySection
    ): List<TubeVideo> =
        when (mode) {
            FeedMode.LIBRARY -> when (section) {
                LibrarySection.LIKED -> prefs.likedVideos()
                LibrarySection.HISTORY -> prefs.history()
                LibrarySection.DOWNLOADS -> loadDownloads()
                LibrarySection.WATCH_LATER -> prefs.watchLater()
            }

            FeedMode.SUBSCRIPTIONS -> subscriptionsFeed()

            FeedMode.SHORTS -> browseShorts(query)

            FeedMode.HOME -> if (query.isNotBlank()) {
                cached("search:$query") { runInterruptible { YouTubeSearchApi.searchVideos(query) } }
            } else {
                chipVideos(chip)
            }
        }

    internal suspend fun browseShorts(
        query: String = "",
        excludeIds: Set<String> = emptySet(),
        excludeTitles: Set<String> = emptySet(),
        previousTailChannelKey: String? = null
    ): List<TubeVideo> {
        val started = SystemClock.elapsedRealtime()
        return shortsGenerator.loadBatch(
            query = query,
            subscriptions = _subscriptions.value,
            history = prefs.history(),
            liked = prefs.likedVideos(),
            watchLater = prefs.watchLater(),
            excludeIds = excludeIds,
            excludeTitles = excludeTitles,
            previousTailChannelKey = previousTailChannelKey
        ).also { logFeedTime("browseShorts", started, it.size) }
    }

    fun loadMoreShorts() {
        val snapshot = _state.value
        if (snapshot.mode != FeedMode.SHORTS || snapshot.isLoading || snapshot.items.isEmpty()) return
        if (_isLoadingMoreShorts.value) return

        val existingItems = snapshot.items
        val existingIds = existingItems.mapTo(HashSet()) { it.id }
        val existingTitles = existingItems
            .map { YouTubeSearchApi.normalizedTitle(it.title) }
            .filter { it.length >= 6 }
            .toSet()
        val tailChannelKey = existingItems.lastOrNull()?.let(TubeShortsFeedGenerator::channelKey)
        val activeQuery = snapshot.query

        _isLoadingMoreShorts.value = true
        loadMoreShortsJob?.cancel()
        loadMoreShortsJob = viewModelScope.launch {
            try {
                val nextBatch = browseShorts(
                    query = activeQuery,
                    excludeIds = existingIds,
                    excludeTitles = existingTitles,
                    previousTailChannelKey = tailChannelKey
                ).filter { it.id !in existingIds }

                if (nextBatch.isNotEmpty()) {
                    _state.update { current ->
                        if (current.mode == FeedMode.SHORTS && current.query == activeQuery) {
                            current.copy(items = (current.items + nextBatch).distinctBy { it.id })
                        } else current
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YouTubeSearchApi.logError("shorts/loadMore", e)
            } finally {
                _isLoadingMoreShorts.value = false
            }
        }
    }

    private suspend fun loadDownloads(): List<TubeVideo> {
        val list = DownloadsStore.getDownloads(getApplication()).first()
        return list.map { it.toTubeVideo() }
    }

    private suspend fun chipVideos(chip: String): List<TubeVideo> = when (chip) {
        "Todo" -> rankTubeHome(cached("home") { mixedHome() }, prefs.likedVideos(), prefs.history())
        "Musica" -> cached("chip:musica") { YouTubeSearchApi.searchVideos("música") }
        "Novedades" -> cached("chip:novedades") { YouTubeSearchApi.searchVideos("noticias de hoy") }
        "En directo" -> cached("chip:live") { kioskOrSearch("live", "en vivo") }
        "Videojuegos" -> cached("chip:gaming") { kioskOrSearch("trending_gaming", "videojuegos") }
        "Infantil" -> cached("chip:infantil") { YouTubeSearchApi.searchVideos("videos infantiles") }
        "Programacion" -> cached("chip:programacion") {
            YouTubeSearchApi.searchVideos("programación tutorial")
        }
        "Podcasts" -> cached("chip:podcasts") {
            kioskOrSearch("trending_podcasts_episodes", "podcast")
        }
        else -> cached("chip:$chip") { YouTubeSearchApi.searchVideos(chip) }
    }

    /**
     * Construye un Home dinámico sin requerir login:
     * combina novedades de suscripciones, intereses recientes (historial/Me gusta)
     * y categorías de descubrimiento rotativas en cada recarga.
     */
    private suspend fun mixedHome(): List<TubeVideo> = coroutineScope {
        val started = SystemClock.elapsedRealtime()
        val subs = prefs.subscriptions().shuffled().take(2)
        val interestSeeds = (prefs.history().take(8) + prefs.likedVideos().take(8))
            .map { it.channel.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .shuffled()
            .take(2)

        val discoveryQueries = DISCOVERY_POOL.shuffled().take(3)

        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<TubeVideo>>>()

        // 1. Novedades de canales suscriptos
        for (sub in subs) {
            jobs += async {
                homeSource("home/sub ${sub.channel}") {
                    if (sub.channelUrl.isNotBlank()) {
                        YouTubeSearchApi.channelVideos(sub.channelUrl, limit = 6)
                    } else {
                        YouTubeSearchApi.searchVideos(sub.channel, limit = 6)
                    }
                }
            }
        }

        // 2. Relacionados a canales vistos o con Me gusta
        for (seed in interestSeeds) {
            jobs += async {
                homeSource("home/seed $seed") { YouTubeSearchApi.searchVideos(seed, limit = 8) }
            }
        }

        // 3. Tendencias + descubrimiento variado
        jobs += async {
            homeSource("home/tendencias") { YouTubeSearchApi.searchVideos("tendencias hoy", limit = 12) }
        }
        for (query in discoveryQueries) {
            jobs += async {
                homeSource("home/$query") { YouTubeSearchApi.searchVideos(query, limit = 10) }
            }
        }

        val lists = jobs.awaitAll().map { it.shuffled() }.shuffled()

        val result = mutableListOf<TubeVideo>()
        val seenIds = mutableSetOf<String>()
        val seenTitles = mutableSetOf<String>()
        var index = 0
        while (result.size < HOME_LIMIT && lists.any { index < it.size }) {
            for (list in lists) {
                val item = list.getOrNull(index) ?: continue
                if (!seenIds.add(item.id)) continue
                val titleKey = YouTubeSearchApi.normalizedTitle(item.title)
                if (!seenTitles.add(titleKey)) continue
                result += item
                if (result.size >= HOME_LIMIT) break
            }
            index++
        }
        result.also { logFeedTime("mixedHome", started, it.size) }
    }

    private suspend fun homeSource(label: String, fetch: () -> List<TubeVideo>): List<TubeVideo> =
        withTimeoutOrNull(2_200L) {
            try {
                OkHttpDownloaderImpl.cancellableExtraction(fetch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YouTubeSearchApi.logError(label, e)
                emptyList()
            }
        }.orEmpty()

    private suspend fun subscriptionsFeed(): List<TubeVideo> = coroutineScope {
        val started = SystemClock.elapsedRealtime()
        val subs = prefs.subscriptions()

        val collected = mutableListOf<TubeVideo>()
        for (batch in subs.take(MAX_SUBSCRIPTION_CHANNELS).chunked(SUBSCRIPTION_BATCH_SIZE)) {
            val batchVideos = batch.map { sub ->
                async { subscriptionUploads(sub) }
            }.awaitAll().flatten()
            collected += batchVideos
        }
        orderSubscriptionFeed(collected, System.currentTimeMillis())
            .also { logFeedTime("subscriptionsFeed", started, it.size) }
    }

    private suspend fun subscriptionUploads(sub: TubeSubscription): List<TubeVideo> = coroutineScope {
        if (sub.channelUrl.isBlank()) {
            return@coroutineScope subscriptionSource(sub) {
                YouTubeSearchApi.searchVideos(sub.channel, includeShorts = true, limit = 12)
                    .filter(sub::matches)
                    .take(6)
            }
        }
        val uploads = async {
            subscriptionSource(sub) { YouTubeSearchApi.channelVideos(sub.channelUrl, limit = 6) }
        }
        val shorts = async {
            subscriptionSource(sub) { YouTubeSearchApi.channelShorts(sub.channelUrl, limit = 6) }
        }
        (uploads.await() + shorts.await()).map { it.copy(channelUrl = sub.channelUrl) }
    }

    private suspend fun subscriptionSource(sub: TubeSubscription, fetch: () -> List<TubeVideo>): List<TubeVideo> =
        try {
            OkHttpDownloaderImpl.cancellableExtraction(fetch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            YouTubeSearchApi.logError("suscripción ${sub.channel}", e)
            emptyList()
        }

    private fun logFeedTime(operation: String, started: Long, items: Int) {
        android.util.Log.d("NuvoxPerf", "$operation ms=${SystemClock.elapsedRealtime() - started} items=$items")
    }

    private fun kioskOrSearch(kioskId: String, fallbackQuery: String): List<TubeVideo> {
        if (kioskId in failedKiosks) return YouTubeSearchApi.searchVideos(fallbackQuery)
        val kiosk = runCatching { YouTubeSearchApi.kioskVideos(kioskId) }
            .onFailure {
                if (it is CancellationException) throw it
                if (it is ExtractionException) failedKiosks.add(kioskId)
                YouTubeSearchApi.logError("kiosco $kioskId", it)
            }
            .getOrDefault(emptyList())
        return kiosk.ifEmpty { YouTubeSearchApi.searchVideos(fallbackQuery) }
    }

    private suspend fun cached(
        key: String,
        loader: suspend () -> List<TubeVideo>
    ): List<TubeVideo> {
        val now = System.currentTimeMillis()
        synchronized(cache) {
            val entry = cache[key]
            if (entry != null && now - entry.loadedAtMs < CACHE_TTL_MS) return entry.items
            cache.remove(key)
        }

        val items = loader()
        currentCoroutineContext().ensureActive()
        if (items.isNotEmpty()) synchronized(cache) { cache[key] = CacheEntry(items, now) }
        return items
    }

    private data class CacheEntry(val items: List<TubeVideo>, val loadedAtMs: Long)

    private companion object {
        const val EMPTY_DOWNLOADS = "Todavía no descargaste ningún video o audio."
        const val HOME_LIMIT = 40
        const val MAX_SUBSCRIPTION_CHANNELS = 30
        const val SUBSCRIPTION_BATCH_SIZE = 6
        const val CACHE_TTL_MS = 10 * 60 * 1000L
        val failedKiosks = ConcurrentHashMap.newKeySet<String>()

        val DISCOVERY_POOL = listOf(
            "documental completo",
            "ciencia y tecnología",
            "curiosidades del mundo",
            "entrevistas podcast",
            "resumen partidos fútbol",
            "historia documental",
            "cine análisis",
            "videojuegos novedades",
            "música en vivo",
            "programación y tecnología"
        )
    }
}
