# 01 · Inventario tecnológico

Corte local del 15 de diciembre de 2026. HEAD 17c995c988ea441f911b875c568fe8e7972bd05b más cambios sin confirmar. El índice de Git lista 270 .kt, 62 XML, seis .kts y cinco .ps1. Los recuentos del índice incluyen entradas eliminadas en disco y omiten altas sin seguimiento. El atlas inferior usa disco. Kotlin/JVM, Kotlin DSL, PowerShell, XML, JSON y TOML dominan el proyecto. Sin crate propio identificado.

|Unidad|Construcción y versión|Superficie|
|---|---|---|
|app|build.gradle.kts 53–78, 95–100, 128–178. Android 3.0.8, API mínima 24, compile/target 37|APK, partición ABI opcional armv7, arm64, x86 y x86_64, variante prueba condicional. Compose Material 3, navegación, Media3, Coil, WorkManager, ML Kit|
|app-tube|build.gradle.kts 53–66, 108–152. Android 1.1.0, 24/37|APK propio, Compose, ViewModel, Media3 con HLS y DASH, Coil, WorkManager|
|desktop|build.gradle.kts 18–28, 37–58, 63–87. 2.1.0|Compose Desktop, JVM, JNA, Windows x64, MSI, UTF-8, MainKt. Tube forma parte del cliente|
|core|build.gradle.kts 23–37|Biblioteca JVM, APIs compartidas, JSON de compilación, pruebas JUnit|
|android-shared y shared-ui|ambos scripts Android 53–54, desktop 28 solo para shared-ui|Fuentes incluidas directamente. Seguridad y sesiones Android, contenido de información, avisos e importación|

settings.gradle.kts incluye cuatro proyectos. Repositorios Google, Maven Central, JitPack y portal de plugins. gradle/libs.versions.toml 2–10, 29–33 fija AGP 9.5.3, Kotlin 2.3.21, BOM Compose 2026.09.00 y Compose Multiplatform 1.9.3. JDK 17 según guía. version.json coincide en números y dirige las entregas a tres repositorios separados. No se verificaron tags remotos.

## Directorios auxiliares

gradle y gradlew aportan el wrapper. scripts contiene publicación y comprobación de releases, build-all-releases.ps1 coordina entregas. branding y docs aportan recursos y documentación. releases, build, .gradle, .kotlin, .idea y .agent son áreas locales o auxiliares fuera del grafo de fuentes. Hay dos respaldos Kotlin de Home y Search en raíz fuera de los source sets. No se infiere abandono por antigüedad. Las declaraciones repetidas de NewPipe y JSON y las dos rutas de descarga merecen comparación antes de consolidar. El código Connect requiere comprobar accesibilidad desde UI. Ver 02.

## Atlas de fuentes

Rutas relativas a la raíz. Cada entrada indica declaraciones y líneas físicas, incluidas funciones privadas. Índice léxico de producción, omite firmas partidas y algunas extensiones, puede incluir declaraciones locales. Los números de los demás informes se resuelven por nombre de archivo y módulo aquí. Se excluyó el archivo protegido antes de abrir fuentes.

### [IncomingShare.kt](../app/src/main/java/com/marco/nuvox/IncomingShare.kt)

app/src/main/java/com/marco/nuvox/IncomingShare.kt

IncomingShare L8 · Playlist L9 · SpotifyLink L10 · Song L11 · isPlaylistShare L14 · classifyIncomingShare L17

### [MainActivity.kt](../app/src/main/java/com/marco/nuvox/MainActivity.kt)

app/src/main/java/com/marco/nuvox/MainActivity.kt

MainActivity L37 · handleIncoming L44 · clipKey L82 · markClipPrompted L85 · checkClipboardForSpotify L90 · onWindowFocusChanged L120 · onResume L125 · onNewIntent L132 · onSaveInstanceState L138 · onCreate L149

### [NuvoxApp.kt](../app/src/main/java/com/marco/nuvox/NuvoxApp.kt)

app/src/main/java/com/marco/nuvox/NuvoxApp.kt

NuvoxApp L14 · onCreate L15

### [AndroidConnectDialog.kt](../app/src/main/java/com/marco/nuvox/connect/AndroidConnectDialog.kt)

app/src/main/java/com/marco/nuvox/connect/AndroidConnectDialog.kt

AndroidConnectDialog L40 · onAvailable L85 · onLost L89 · onDiscoveryStarted L105 · onDiscoveryStopped L106 · onStartDiscoveryFailed L107 · onStopDiscoveryFailed L110 · onServiceFound L111 · onServiceLost L114 · withPermission L123 · beginPairing L129 · connect L140 · resolve L143 · perform L166 · resolveConnectService L261 · onResolveFailed L264 · onServiceResolved L265 · connectEndpoint L275 · RemoteControls L281

### [AndroidConnectPlayer.kt](../app/src/main/java/com/marco/nuvox/connect/AndroidConnectPlayer.kt)

app/src/main/java/com/marco/nuvox/connect/AndroidConnectPlayer.kt

AndroidConnectPlayer L16 · snapshot L24 · control L37 · prepareTransfer L57 · pauseForTransfer L78 · connectTrack L89

### [AndroidPlatform.kt](../app/src/main/java/com/marco/nuvox/data/AndroidPlatform.kt)

app/src/main/java/com/marco/nuvox/data/AndroidPlatform.kt

AndroidLogSink L8 · d L9 · w L13 · e L18 · AndroidKeyValueStore L29 · getString L33 · getBoolean L35 · getAllStrings L37 · edit L45 · putString L48 · putBoolean L49 · remove L50 · clear L51

### [AppSettings.kt](../app/src/main/java/com/marco/nuvox/data/AppSettings.kt)

app/src/main/java/com/marco/nuvox/data/AppSettings.kt

GoogleAccountProfile L29 · AppSettings L38 · VideoOpenMode L40 · PlayerLayoutStyle L42 · StreamingQuality L47 · clearGuestRecentsAsync L147 · init L267 · publishActiveProfile L335 · SessionTrackingContext L339 · getApplicationContext L340 · getSharedPreferences L342 · updateIncognitoMode L352 · updatePlayerLayoutStyle L359 · updateCatalogCountry L366 · updateAccentColorHex L375 · updatePureBlackAmoled L382 · updateSponsorBlockEnabled L389 · updateDynamicArtworkColor L396 · updateArtworkCornerRadiusDp L403 · updateGridColumnsMode L410 · updateKeepScreenOnLyrics L418 · updateLyricsFontSizeSp L425 · updateLyricsCentered L433 · updateDefaultLyricsOffsetMs L440 · updateWifiStreamingQuality L447 · updateMobileStreamingQuality L454 · updateVolumeNormalization L461 · updateMaxRecentSongsShown L468 · updateSaveSearchHistory L476 · markOnboardingCompleted L483 · completeOnboarding L489 · triggerOnboardingReplay L493 · syncAccountsState L499 · persistPendingAddState L548 · prepareForAddAccount L557 · cancelPendingAddAccount L582 · nextAccountName L609 · onLoginDetected L617 · updateAccountPhoto L651 · updateAccountPhoto L666 · switchToAccount L670 · switchToGuestMode L706 · updateAccountProfile L721 · removeAccount L735 · hasSnapshot L767 · discoverSessionPrefNames L779 · saveSessionSnapshot L786 · restoreSessionSnapshot L871 · clearWebViewCookies L955 · loadAccountsFromPrefs L964 · saveAccountsToPrefs L1017 · updateVideoOpenMode L1043 · updateMaxVideoHeight L1049 · updateSkipSilence L1055 · updatePlaybackSpeed L1061 · updateDebugLogs L1067 · updateResumeOnHeadphones L1073 · updateAutoplay L1079 · updateGaplessPlayback L1087 · updateCrossfadeSeconds L1094 · updatePodcastVideoPreview L1102 · updatePodcastPreviewOnMetered L1109 · updateAudioCacheMaxMb L1116 · addListener L1125 · notifyChanged L1130 · CacheTools L1137 · register L1141 · sizeBytes L1146 · clear L1148 · dirSize L1164 · formatBytes L1168

### [AuthorizedMusicDownloads.kt](../app/src/main/java/com/marco/nuvox/data/AuthorizedMusicDownloads.kt)

app/src/main/java/com/marco/nuvox/data/AuthorizedMusicDownloads.kt

AuthorizedMusicDownloads L6 · urlFor L11

### [DownloadActions.kt](../app/src/main/java/com/marco/nuvox/data/DownloadActions.kt)

app/src/main/java/com/marco/nuvox/data/DownloadActions.kt

downloadSong L37 · downloadSong L41 · downloadSongs L51 · enqueueMusicDownload L86 · musicDownloadRequest L121 · hasDownloadNetwork L142 · logMusicDownload L148 · publishAudioToMusicFolder L154 · musicDownloadError L197 · deleteDownload L200 · deletePublishedAudio L219 · deletePlaylistDownloads L247 · toSearchResult L251

### [DownloadNotifications.kt](../app/src/main/java/com/marco/nuvox/data/DownloadNotifications.kt)

app/src/main/java/com/marco/nuvox/data/DownloadNotifications.kt

DownloadNotifications L10 · ensureChannel L18 · buildDownloadingNotification L36

### [LocalAudioArtwork.kt](../app/src/main/java/com/marco/nuvox/data/LocalAudioArtwork.kt)

app/src/main/java/com/marco/nuvox/data/LocalAudioArtwork.kt

deviceAudioUri L28 · localArtworkUri L38 · songArtworkUri L43 · LocalAudioArtworkProvider L57 · onCreate L58 · getType L59 · sizeOf L62 · openAssetFile L70 · loadCover L93 · albumCover L111 · platformCover L127 · decodeEmbeddedCover L135 · encodeCover L146 · readArtwork L163 · query L171 · insert L173 · update L174 · delete L176

### [MusicDownloadWorker.kt](../app/src/main/java/com/marco/nuvox/data/MusicDownloadWorker.kt)

app/src/main/java/com/marco/nuvox/data/MusicDownloadWorker.kt

MusicDownloadWorker L17 · doWork L32 · createForegroundInfo L159

### [Newreleasesscheduler.kt](../app/src/main/java/com/marco/nuvox/data/Newreleasesscheduler.kt)

app/src/main/java/com/marco/nuvox/data/Newreleasesscheduler.kt

NewReleasesScheduler L17 · scheduleDaily L20

### [Newreleasesworker.kt](../app/src/main/java/com/marco/nuvox/data/Newreleasesworker.kt)

app/src/main/java/com/marco/nuvox/data/Newreleasesworker.kt

NewReleasesWorker L12 · doWork L17 · artistNamesFromPlaylists L57

### [VideoFileDownloader.kt](../app/src/main/java/com/marco/nuvox/data/VideoFileDownloader.kt)

app/src/main/java/com/marco/nuvox/data/VideoFileDownloader.kt

VideoDownloadException L29 · downloadVideoFile L42 · downloadTrack L111 · hasBothTracks L135 · publishVideo L153 · muxVideoAndAudio L180 · findMediaTrack L229 · createMuxBuffer L236 · writeMuxSample L242

### [Screen.kt](../app/src/main/java/com/marco/nuvox/navigation/Screen.kt)

app/src/main/java/com/marco/nuvox/navigation/Screen.kt

Screen L14 · Home L20 · Search L21 · Library L22 · Explore L23

### [AndroidLyricsTranslation.kt](../app/src/main/java/com/marco/nuvox/player/AndroidLyricsTranslation.kt)

app/src/main/java/com/marco/nuvox/player/AndroidLyricsTranslation.kt

AndroidLyricsTranslation L22 · detectLanguage L26 · translateLines L35 · hasInternetWifi L63 · AndroidLyricsModels L71 · downloaded L74 · delete L78 · awaitResult L89 · androidLyricsTranslator L100

### [AudioDiskCache.kt](../app/src/main/java/com/marco/nuvox/player/AudioDiskCache.kt)

app/src/main/java/com/marco/nuvox/player/AudioDiskCache.kt

ConfigurableLruCacheEvictor L27 · requiresCacheSpanTouches L37 · onCacheInitialized L39 · onStartFile L42 · onSpanAdded L49 · onSpanRemoved L56 · onSpanTouched L62 · updateMaxBytes L68 · evictCache L75 · compareSpansLru L86 · AudioDiskCache L106 · buildCacheKey L122 · extractItag L125 · isLiveStreamUrl L128 · getOrCreate L136 · updateMaxSizeMb L153 · usedBytes L167 · isCompletelyCached L170 · preparePartialCacheForItag L181 · evictVideo L199

### [Equalizercontroller.kt](../app/src/main/java/com/marco/nuvox/player/Equalizercontroller.kt)

app/src/main/java/com/marco/nuvox/player/Equalizercontroller.kt

EqualizerInfo L20 · defaultOfflinePreview L39 · levelsFor L59 · EqualizerInfoHolder L64 · publish L71 · bindController L75 · previewLive L80 · EqualizerController L92 · attach L104 · apply L239 · releaseEffects L338 · release L353

### [Equalizersection.kt](../app/src/main/java/com/marco/nuvox/player/Equalizersection.kt)

app/src/main/java/com/marco/nuvox/player/Equalizersection.kt

nuvoxListItemColors L79 · EqualizerViewModel L85 · setEnabled L93 · setLimiterEnabled L97 · applyBuiltInPreset L101 · setSystemPreset L119 · setBand L134 · setPreampMb L153 · setBassBoost L165 · setVirtualizerStrength L176 · resetFlat L187 · saveCustomProfile L205 · applyCustomProfile L237 · deleteCustomProfile L257 · EqualizerSettingsSection L272 · pushLiveAudioPreview L353 · EqualizerResponseCurveCard L604 · yForMb L655 · PresetChips L731 · DspGainSlider L787 · EffectPercentSlider L830 · formatFreq L870

### [Equalizersettings.kt](../app/src/main/java/com/marco/nuvox/player/Equalizersettings.kt)

app/src/main/java/com/marco/nuvox/player/Equalizersettings.kt

CustomEqualizerProfile L22 · EqualizerSettings L42 · EqualizerSettingsRepository L59 · update L64 · toSettings L82 · get L116 · encodeCustomProfiles L121 · decodeCustomProfiles L137

### [ExploreVideoMediaSource.kt](../app/src/main/java/com/marco/nuvox/player/ExploreVideoMediaSource.kt)

app/src/main/java/com/marco/nuvox/player/ExploreVideoMediaSource.kt

ExploreVideoMediaSource L34 · getMediaItem L45 · prepareSourceInternal L47 · resolveUrls L74 · onChildSourceInfoRefreshed L93 · getWindow L95 · maybeThrowSourceInfoRefreshError L105 · createPeriod L110 · releasePeriod L113 · releaseSourceInternal L117

### [Headphonesresume.kt](../app/src/main/java/com/marco/nuvox/player/Headphonesresume.kt)

app/src/main/java/com/marco/nuvox/player/Headphonesresume.kt

HeadphonesResumeController L33 · onPlayWhenReadyChanged L46 · onAudioDevicesAdded L55 · start L68 · updatePlayer L76 · release L83

### [MediaControllerExt.kt](../app/src/main/java/com/marco/nuvox/player/MediaControllerExt.kt)

app/src/main/java/com/marco/nuvox/player/MediaControllerExt.kt

withPlaybackController L21 · onDisconnected L30 · rememberMediaController L71

### [MiniPlayer.kt](../app/src/main/java/com/marco/nuvox/player/MiniPlayer.kt)

app/src/main/java/com/marco/nuvox/player/MiniPlayer.kt

MiniPlayer L41 · onIsPlayingChanged L67 · onMediaItemTransition L70 · onPlaybackStateChanged L73

### [Playbackerrorrecoverypolicy.kt](../app/src/main/java/com/marco/nuvox/player/Playbackerrorrecoverypolicy.kt)

app/src/main/java/com/marco/nuvox/player/Playbackerrorrecoverypolicy.kt

PlaybackErrorRecoveryPolicy L11 · onError L12 · onPlaybackReady L13 · SkipBrokenItemPolicy L27 · isStreamSwitchableError L40 · onPlaybackReady L52 · onError L60 · onErrorCode L64

### [PlaybackQueue.kt](../app/src/main/java/com/marco/nuvox/player/PlaybackQueue.kt)

app/src/main/java/com/marco/nuvox/player/PlaybackQueue.kt

PlaybackQueue L41 · setAutoplayEnabled L70 · SourcePlaylistInfo L77 · setSourcePlaylist L95 · consumePendingSource L112 · persistSourcePlaylist L121 · loadPersistedSourcePlaylist L135 · init L167 · restoreQueueFromDisk L181 · awaitRestore L233 · attachAndRestore L235 · requestPersist L244 · WidgetSnapshot L254 · syncWidgetNow L265 · syncWidgetIfChanged L272 · pushWidget L274 · WidgetAction L295 · handleWidgetAction L297 · applyWidgetAction L311 · registerServicePlayer L336 · detachPlayer L344 · unbind L357 · ensureBound L365 · onTimelineChanged L370 · onMediaItemTransition L375 · onIsPlayingChanged L384 · onPlaybackStateChanged L389 · onPlayerError L396 · pushQueueStateIntoPlayer L426 · syncCurrentIndexOrQueueFromPlayer L435 · syncQueueStateFromPlayer L461 · toExoRepeatMode L475 · hasNext L481 · hasPrevious L486 · computeNextIndexFallback L491 · playFrom L502 · reloadExploreVideo L528 · playExploreQueueAsAudio L538 · videoPlaybackUri L551 · playNext L554 · playPrevious L563 · playAt L572 · watchLoading L581 · onPlaybackStateChanged L585 · onPlayerError L592 · toggleShuffle L602 · cycleRepeatMode L610 · moveItem L622 · removeAt L630 · insertNext L638 · appendToQueue L640 · addToQueue L642 · clearQueue L663 · startMix L687 · pausePlayback L706 · resolveConnectUri L711 · canOpenConnectTrack L714 · openConnectTrack L722 · buildMediaItem L742 · toSearchResult L763 · playbackUri L779 · findDownloadedOrDeviceUri L782 · currentStreamingQuality L808 · resolveRemoteStreamUri L816 · resolveStreamUri L825 · resolveAudioUrl L833 · onSongBecameCurrent L849 · fetchAndAppendSmartRadio L871

### [PlaybackService.kt](../app/src/main/java/com/marco/nuvox/player/PlaybackService.kt)

app/src/main/java/com/marco/nuvox/player/PlaybackService.kt

AppliedPlayback L69 · PreparedStandbySpec L79 · progressTitle L87 · progressChannel L90 · progressThumbnail L94 · PlaybackService L98 · onPlayerError L133 · onAudioSessionIdChanged L142 · onMediaItemTransition L149 · onPositionDiscontinuity L162 · onIsPlayingChanged L196 · onTracksChanged L212 · onEvents L217 · onPlaybackStateChanged L238 · onTimelineChanged L264 · onCreate L271 · getRetryDelayMsFor L278 · createMediaSource L292 · buildDeckPlayer L350 · getOrCreateStandbyPlayer L375 · attachActiveListeners L380 · detachActiveListeners L385 · extractReplayGain L392 · onTrackBecameActive L412 · updateTransitions L464 · prepareStandbyForNextTrack L547 · startOverlappingCrossfade L598 · invalidatePreparedStandby L694 · resetStandbyDeck L701 · applyVolume L713 · cancelCrossfadeAndRestoreVolume L718 · skipUnplayable L729 · saveResumePosition L743 · saveEpisodeProgress L761 · currentSettings L777 · applySettings L787 · onGetSession L809 · onTaskRemoved L811 · onDestroy L820

### [Playersettingsbinder.kt](../app/src/main/java/com/marco/nuvox/player/Playersettingsbinder.kt)

app/src/main/java/com/marco/nuvox/player/Playersettingsbinder.kt

bindPlayerSettings L30 · apply L33

### [SleepTimer.kt](../app/src/main/java/com/marco/nuvox/player/SleepTimer.kt)

app/src/main/java/com/marco/nuvox/player/SleepTimer.kt

SleepTimer L28 · start L39 · cancel L62 · startTicker L71

### [SmartAudioCacheDataSource.kt](../app/src/main/java/com/marco/nuvox/player/SmartAudioCacheDataSource.kt)

app/src/main/java/com/marco/nuvox/player/SmartAudioCacheDataSource.kt

PlaybackChunkedHttpDataSource L31 · open L39 · openChunk L61 · read L96 · close L114 · userAgentForStreamUrl L130 · SmartAudioCacheDataSource L156 · addTransferListener L166 · open L172 · read L224 · getUri L227 · getResponseHeaders L229 · close L232 · Factory L238 · createDataSource L274

### [AccountMenuButton.kt](../app/src/main/java/com/marco/nuvox/ui/AccountMenuButton.kt)

app/src/main/java/com/marco/nuvox/ui/AccountMenuButton.kt

AccountMenuActions L49 · exportNuvoxBackupJson L57 · importNuvoxBackupJson L61 · AccountMenuButton L71 · AccountMenuRow L336 · NuvoxFaqBottomSheet L376 · NuvoxAboutBottomSheet L468 · AboutCardRow L526

### [Addpodcastdialog.kt](../app/src/main/java/com/marco/nuvox/ui/Addpodcastdialog.kt)

app/src/main/java/com/marco/nuvox/ui/Addpodcastdialog.kt

TopicIdea L60 · AddPodcastDialog L91 · TopicChip L269 · AddPodcastResultRow L282

### [AddToPlaylistDialog.kt](../app/src/main/java/com/marco/nuvox/ui/AddToPlaylistDialog.kt)

app/src/main/java/com/marco/nuvox/ui/AddToPlaylistDialog.kt

AddToPlaylistDialog L33 · save L47

### [ArtistScreen.kt](../app/src/main/java/com/marco/nuvox/ui/ArtistScreen.kt)

app/src/main/java/com/marco/nuvox/ui/ArtistScreen.kt

ArtistDetailsCache L58 · Entry L60 · get L64 · put L73 · ArtistScreen L79 · ArtistSongRow L425 · ArtistReleaseCard L478

### [ChartsScreen.kt](../app/src/main/java/com/marco/nuvox/ui/ChartsScreen.kt)

app/src/main/java/com/marco/nuvox/ui/ChartsScreen.kt

toSearchResult L43 · ChartsScreen L63 · handleChartsItemClick L151 · ChartsSectionContent L171 · ChartsCard L196 · ChartsRow L215 · ChartsThumbnail L244

### [ContinueSharedSong.kt](../app/src/main/java/com/marco/nuvox/ui/ContinueSharedSong.kt)

app/src/main/java/com/marco/nuvox/ui/ContinueSharedSong.kt

ContinueSharedSong L21

### [Creatoroptionssheet.kt](../app/src/main/java/com/marco/nuvox/ui/Creatoroptionssheet.kt)

app/src/main/java/com/marco/nuvox/ui/Creatoroptionssheet.kt

CreatorOptionsSheet L19

### [Downloadsscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Downloadsscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Downloadsscreen.kt

DownloadsScreen L63 · DownloadedSongRow L294

### [ExploreScreen.kt](../app/src/main/java/com/marco/nuvox/ui/ExploreScreen.kt)

app/src/main/java/com/marco/nuvox/ui/ExploreScreen.kt

resolveMoodStripeColor L86 · isMoodOrGenreSection L107 · iconForShortcut L115 · toSearchResult L122 · isMusicVideo L133 · DisplayMoodPill L139 · buildMoodPills L145 · ExploreScreen L181 · playSection L259 · YTMusicMoodsHorizontalGrid L551 · YTMusicMoodStripeButton L580 · AllMoodsAndGenresSheet L616 · VideoChoiceSheet L681 · VideoChoiceRow L719 · ExploreSectionHeader L734 · ExploreSectionContent L773 · ExploreCard L806 · ExploreRow L849 · ExploreVideoOptions L904 · ExploreThumbnail L931

### [Followingfeed.kt](../app/src/main/java/com/marco/nuvox/ui/Followingfeed.kt)

app/src/main/java/com/marco/nuvox/ui/Followingfeed.kt

PodcastSubTab L55 · PodcastSubTabs L58 · SubTabLabel L77 · FollowingHeader L97 · FollowingEmptyState L108 · FollowingLoading L148 · FollowingMessage L159 · FeedEpisodeRow L187 · FeedProgressBar L285 · feedProgressLabel L301 · formatFeedRemaining L307

### [GoogleSongSearchButton.kt](../app/src/main/java/com/marco/nuvox/ui/GoogleSongSearchButton.kt)

app/src/main/java/com/marco/nuvox/ui/GoogleSongSearchButton.kt

GoogleSongSearchButton L25 · tryOpenGoogleActivity L71

### [Historyscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Historyscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Historyscreen.kt

HistoryScreen L54

### [HomeScreen.kt](../app/src/main/java/com/marco/nuvox/ui/HomeScreen.kt)

app/src/main/java/com/marco/nuvox/ui/HomeScreen.kt

HomeMenuTarget L97 · SongActions L98 · Song L99 · CatalogPlaylist L100 · CatalogArtist L101 · HomeSectionRenderKind L104 · renderKindFor L113 · toSearchResult L131 · HomeUiState L142 · Loading L143 · Success L144 · Error L145 · ytThumb L156 · loadHomeState L165 · fetchCatalogPlaylistSongs L193 · HomeFilter L200 · MusicSub L207 · PodcastSub L216 · PodcastCardData L250 · toCard L257 · toCard L258 · PodcastGroup L260 · LatestEpisode L262 · toSearchResult L268 · PodcastDiscoverCache L279 · LatestEpisodesCache L286 · safeSearchPodcasts L290 · loadDiscoverGroups L299 · loadPodcastGroups L311 · loadLatestEpisodes L324 · approximateAgeMinutes L354 · HomeRecentEpisode L376 · toSearchResult L388 · formatHomeDuration L402 · formatHomeRemaining L409 · RecentShelfHeader L423 · RecentEpisodeCard L451 · RecentMusicCard L507 · HomeScreen L543 · musicSubDedicatedScreen L1427 · SpotifyReleaseCard L1510 · HomePillsBar L1619 · podcastsTab L1740 · PodcastSearchField L2025 · PodcastTopicChip L2060 · HomePodcastResultRow L2078 · PodcastCardsRow L2136 · PodcastCard L2151 · LatestEpisodeRow L2206 · HomeSectionBlock L2273 · ShortcutQuickPickCard L2427 · RequestMusicBanner L2466 · CatalogCard L2505 · SectionHeader L2546 · QuickPickCard L2564 · StandardCard L2604 · PlaylistCard L2651 · ArtistCard L2704 · StationCard L2748 · DetailedListItem L2804 · HomeSongQuickSheet L2882 · HomeQuickSheetRow L2947 · HomeStateCache L2975 · get L2981 · put L2987

### [ImmersiveLyricsComponents.kt](../app/src/main/java/com/marco/nuvox/ui/ImmersiveLyricsComponents.kt)

app/src/main/java/com/marco/nuvox/ui/ImmersiveLyricsComponents.kt

ReChordImmersiveLyricsOverlay L128 · ReChordSyncedLyricsList L509 · MusicalInterludeDots L767 · ReChordInteractivePlainLyrics L816 · EmptyOrErrorLyricsState L913 · LyricsCandidatePickerDialog L979 · shareLyricsText L1210

### [LibraryModals.kt](../app/src/main/java/com/marco/nuvox/ui/LibraryModals.kt)

app/src/main/java/com/marco/nuvox/ui/LibraryModals.kt

LibraryBottomSheet L28 · libraryDialogModifier L67 · LibraryAlertDialog L72

### [LibraryScreen.kt](../app/src/main/java/com/marco/nuvox/ui/LibraryScreen.kt)

app/src/main/java/com/marco/nuvox/ui/LibraryScreen.kt

SortOption L129 · LibraryFilter L135 · SmartAutoPlaylist L137 · LibraryScreen L149 · ChannelGridItem L2088 · PodcastGridItem L2143 · FeedEpisodeGridItem L2200 · LibraryPulseDashboard L2259 · PulseMetricPill L2353 · DuplicateSongsBanner L2372 · SmartPlaylistsSection L2424 · SmartPlaylistBottomSheet L2542 · UnifiedChannelsCarousel L2674 · UnifiedArtistChannelRow L2734 · PinnedSection L2789 · PinnedCard L2819 · EmptyLibraryMessage L2863 · CreatorCard L2873 · CreateMenuItem L2916 · LibraryFilterChip L2934 · PlaylistRow L2953 · LibraryItemRow L3006 · AlbumRow L3058 · PlaylistGridItem L3089 · AlbumGridItem L3136 · LibraryGridItem L3167 · upscaledCover L3209 · PodcastRow L3215 · ChannelRow L3259 · SpotifyNestedFilterRow L3292 · SpotifyMergedPill L3445 · SpotifyLikedSongsGridItem L3491 · SpotifyLocalFilesGridItem L3548 · SpotifyAddArtistGridItem L3592 · SpotifyImportMusicGridItem L3628 · SpotifyLocalFilesView L3664 · SpotifyPermissionSettingsDialog L3764 · scanDeviceAudioFiles L3825

### [LoginScreen.kt](../app/src/main/java/com/marco/nuvox/ui/LoginScreen.kt)

app/src/main/java/com/marco/nuvox/ui/LoginScreen.kt

isAllowedLoginUrl L50 · secureAuthLog L63 · findActivity L69 · clearLoginCookies L78 · LoginScreen L133 · shouldOverrideUrlLoading L187 · onPageStarted L206 · onPageFinished L219 · ProfilePhotoResult L278 · parseProfilePhotoResult L284 · readStringList L293 · runProfilePhotoExtraction L312 · awaitProfilePhotoFromWebView L336

### [LyricsModelsDialog.kt](../app/src/main/java/com/marco/nuvox/ui/LyricsModelsDialog.kt)

app/src/main/java/com/marco/nuvox/ui/LyricsModelsDialog.kt

LyricsModelsDialog L27

### [LyricsTranslationControls.kt](../app/src/main/java/com/marco/nuvox/ui/LyricsTranslationControls.kt)

app/src/main/java/com/marco/nuvox/ui/LyricsTranslationControls.kt

rememberLyricsTranslationResult L38 · LyricsTranslationControls L57 · LyricsMenu L120

### [MainScreen.kt](../app/src/main/java/com/marco/nuvox/ui/MainScreen.kt)

app/src/main/java/com/marco/nuvox/ui/MainScreen.kt

formatEpisodeDurationText L79 · MainScreen L87 · openSearch L313

### [MoodGenreDetailScreen.kt](../app/src/main/java/com/marco/nuvox/ui/MoodGenreDetailScreen.kt)

app/src/main/java/com/marco/nuvox/ui/MoodGenreDetailScreen.kt

MoodGenreDetailScreen L51 · tracksFor L77 · tell L82 · runAction L84 · actOnTracks L395 · MoodAction L467 · Playlist L468 · Song L469

### [MoodTrackSelection.kt](../app/src/main/java/com/marco/nuvox/ui/MoodTrackSelection.kt)

app/src/main/java/com/marco/nuvox/ui/MoodTrackSelection.kt

MoodTracks L12 · loadMoodTracks L14

### [Networkmonitor.kt](../app/src/main/java/com/marco/nuvox/ui/Networkmonitor.kt)

app/src/main/java/com/marco/nuvox/ui/Networkmonitor.kt

NetworkMonitor L45 · hasInternet L52 · isNetworkError L70 · rememberIsOnline L83 · onAvailable L90 · onLost L94 · onCapabilitiesChanged L98 · OfflineEmptyState L126 · OfflineSearchState L190

### [Nowplayinghighlight.kt](../app/src/main/java/com/marco/nuvox/ui/Nowplayinghighlight.kt)

app/src/main/java/com/marco/nuvox/ui/Nowplayinghighlight.kt

NowPlaying L46 · isNowPlaying L58 · nowPlayingBackground L64 · NowPlayingCoverOverlay L75 · NowPlayingBars L89

### [NuvoxWidgetProvider.kt](../app/src/main/java/com/marco/nuvox/ui/NuvoxWidgetProvider.kt)

app/src/main/java/com/marco/nuvox/ui/NuvoxWidgetProvider.kt

NuvoxWidgetProvider L33 · onUpdate L35 · onReceive L61 · pushUpdate L139 · updateAllWidgets L157 · renderWidgets L230 · buildBroadcastPending L291

### [OnboardingOverlay.kt](../app/src/main/java/com/marco/nuvox/ui/OnboardingOverlay.kt)

app/src/main/java/com/marco/nuvox/ui/OnboardingOverlay.kt

BubblePosition L70 · OnboardingStep L78 · NuvoxOnboardingOverlay L139 · TargetSpotlightIndicator L227 · OnboardingBubbleCard L399

### [PlayerScreen.kt](../app/src/main/java/com/marco/nuvox/ui/PlayerScreen.kt)

app/src/main/java/com/marco/nuvox/ui/PlayerScreen.kt

SongCreditsInfo L137 · PlayerScreen L154 · seekByDelta L210 · shareCurrentSong L271 · copyCurrentSongLink L285 · showUnavailable L292 · currentSongForPlaylist L299 · startOriginalMix L320 · saveCurrentQueueAsPlaylist L346 · resetPlayerDrag L410 · snapSheet L506 · onIsPlayingChanged L546 · onPositionDiscontinuity L551 · onPlaybackStateChanged L558 · onMediaItemTransition L564 · ArtworkSeekFeedbackOverlay L1500 · SeekStepButton L1582 · fetchSongCreditsInfo L1610 · translateCreditRole L1733 · formatPlayCount L1751 · SongCreditsSheetContent L1761 · CreditRowItem L1897 · cleanLyricsTitle L1940 · cleanLyricsArtist L1943 · SheetMiniPlayer L1947 · SongOverflowSheetContent L1996 · OverflowQuickPill L2188 · OverflowGroupDivider L2221 · OverflowMenuItem L2229 · UpNextTabContent L2259 · reorderTarget L2552 · AudioWaveIndicator L2559 · PlayerLyricsPeekCard L2604 · PlayerScrollSections L2688 · PlayerLyricsScrollSection L2835 · LyricsTabContent L2980 · LyricsBody L3114 · SyncedLyrics L3197 · SimilarTabContent L3260 · PlayerActionIcon L3840 · PlayerModeToggle L3873 · formatTime L3911

### [Playlistdetailscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Playlistdetailscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Playlistdetailscreen.kt

isPlayCountOrNoise L102 · sanitizeTrackArtist L114 · fetchRealArtistForVideo L130 · dominantColorOf L154 · looksLikeCatalogBrowseId L180 · PlaylistDetailScreen L191 · ProPlaylistOptionsBottomSheet L1214 · ProSheetOptionRow L1330 · PlaylistSongRow L1370 · PlaylistSortOption L1492 · PlaylistSearchAndSortBar L1499 · PlaylistSortSheet L1597

### [Playlistoptionssheet.kt](../app/src/main/java/com/marco/nuvox/ui/Playlistoptionssheet.kt)

app/src/main/java/com/marco/nuvox/ui/Playlistoptionssheet.kt

PlaylistOptionsSheet L39 · PlaylistTopTile L191 · PlaylistFlatOptionRow L227

### [Podcastcategoryscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Podcastcategoryscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Podcastcategoryscreen.kt

PodcastCategory L39 · PodcastCategoryScreen L62 · CategoryPodcastCell L163

### [Podcastdetailscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Podcastdetailscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Podcastdetailscreen.kt

PodcastDetailTab L121 · SimilarPodcastShow L127 · PodcastDetailScreen L136 · discoverSimilarPodcastCreators L1296 · fetchYtMusicPodcastShows L1428 · collectPodcastRenderers L1466 · parseTwoRowItemForPodcastShow L1493 · parseResponsiveItemForPodcastShow L1524 · fetchYtMusicPodcastEpisodes L1578 · collectEpisodeItems L1616 · findPodcastBrowseIdInRuns L1681 · extractRunsText L1694 · extractBestThumbnail L1703 · toSearchResult L1709 · canUsePreview L1720 · FeaturedEpisodeCard L1732 · EpisodePreviewVideo L1877 · onRenderedFirstFrame L1903 · onPlaybackStateChanged L1907 · onPlayerError L1915 · EpisodeProgressBar L1955 · progressLabel L1970 · formatRemaining L1976 · PodcastEpisodeRow L1991

### [PodcastImageHelper.kt](../app/src/main/java/com/marco/nuvox/ui/PodcastImageHelper.kt)

app/src/main/java/com/marco/nuvox/ui/PodcastImageHelper.kt

podcastCoverRequest L11

### [Podcastsexplorescreens.kt](../app/src/main/java/com/marco/nuvox/ui/Podcastsexplorescreens.kt)

app/src/main/java/com/marco/nuvox/ui/Podcastsexplorescreens.kt

PodcastTopic L96 · PodcastTopicGroup L102 · localCountryName L106 · local L111 · categoryGroup L113 · podcastCategoryColor L199 · PodcastSearchCache L205 · search L209 · searchArgentina L218 · SpotifyRankMovement L222 · SpotifyChartEntry L226 · SpotifyPodcastChartsApi L317 · fetchChart L322 · tryFetchFromSpotifyEndpoint L377 · parseSpotifyChartJson L410 · resolveCoverAndBrowseId L474 · ArgentinaPodcastFilter L507 · norm L528 · isArgentine L552 · only L568 · localCarousels L584 · PodcastsEntryCard L595 · PodcastsHomeScreen L635 · PodcastEditorialSquareCard L931 · PodcastRankingScreen L975 · PodcastChartsHubView L1114 · SpotifyChartSquareTile L1207 · PodcastCountryPickerView L1269 · PodcastChartDetailView L1330 · PodcastNewScreen L1552 · PodcastCategoriesScreen L1771 · PodcastTopicScreen L1839 · AudiobookCategoryTileData L1944 · FeaturedAudiobookPreview L2050 · AudiobookCatalogCache L2089 · AudiobooksHomeScreen L2094 · AudiobookCategoryDetailView L2358 · AudiobookCatalogRow L2683 · AudiobookSquareCard L2778 · AudiobookPreviewFeatureCard L2831 · LiveConcertEvent L2948 · LiveVenueData L2957 · LiveEventsHomeScreen L3005 · LiveFilterPill L3400 · LiveConcertCard L3438 · VenueGreenCard L3515 · LiveVenuesFullScreen L3587 · DatesCalendarBottomSheet L3671 · GenresFilterBottomSheet L3826 · CityPickerBottomSheet L3928 · LargeEpisodeCard L3983 · PodcastTopBar L4077 · PodcastCategoryTile L4113 · PodcastCover L4174 · PodcastCarouselCard L4200 · PodcastGridCard L4233

### [Recentepisodesscreen.kt](../app/src/main/java/com/marco/nuvox/ui/Recentepisodesscreen.kt)

app/src/main/java/com/marco/nuvox/ui/Recentepisodesscreen.kt

RecentsFilter L49 · RecentEpisode L51 · RecentEpisodesScreen L64 · RecentEpisodeRow L212 · RecentEpisodesEntryRow L282 · dayLabel L321 · formatRecentRemaining L339

### [SettingsScreen.kt](../app/src/main/java/com/marco/nuvox/ui/SettingsScreen.kt)

app/src/main/java/com/marco/nuvox/ui/SettingsScreen.kt

ClearTarget L77 · SettingsCategory L79 · sanitizeGoogleAvatarUrl L123 · fetchProfilePhotoUrl L138 · downloadAvatarBitmap L200 · resolveCookiesAndSapisidHash L242 · SettingsScreen L276 · SettingsSectionTitle L1246 · PlayerStyleVisualSelector L1257 · AccentColorSwatchSelector L1531 · SettingsCategoryTitleCard L1585 · formatSpeed L1633 · AccountHeroCard L1637 · AccountAvatar L1823 · AccountSwitcherDialog L1869 · EditAccountDialog L2062 · SettingsGroupCard L2144 · SettingsDivider L2156 · SettingsRow L2167 · SettingsSwitchRow L2240 · SettingsChoiceRow L2292 · IconBadge L2381 · ConfirmDialog L2406

### [SongActions.kt](../app/src/main/java/com/marco/nuvox/ui/SongActions.kt)

app/src/main/java/com/marco/nuvox/ui/SongActions.kt

PlaybackShortcut L20 · Song L21 · Playlist L22 · playbackShortcut L27 · shareSong L43 · shareCatalogPlaylist L48 · shareMedia L54 · pinSongShortcut L62 · pinPlaylistShortcut L66 · pinPlaybackShortcut L70

### [SongOptionsSheet.kt](../app/src/main/java/com/marco/nuvox/ui/SongOptionsSheet.kt)

app/src/main/java/com/marco/nuvox/ui/SongOptionsSheet.kt

OptionsTarget L39 · Song L40 · Playlist L41 · SongOptionsSheet L52 · SheetDivider L315 · QuickTileButton L326 · OptionRow L370

### [VideoDownloadActions.kt](../app/src/main/java/com/marco/nuvox/ui/VideoDownloadActions.kt)

app/src/main/java/com/marco/nuvox/ui/VideoDownloadActions.kt

rememberVideoDownloader L50 · enqueueVideoDownloads L65 · enqueueAndAwaitVideoDownload L104 · TransferProgress L135 · VideoDownloadWorker L137 · doWork L142 · createForegroundInfo L195 · failure L222

### [Videoplayerdialog.kt](../app/src/main/java/com/marco/nuvox/ui/Videoplayerdialog.kt)

app/src/main/java/com/marco/nuvox/ui/Videoplayerdialog.kt

VideoResizeMode L123 · SettingsSubMenu L129 · buildVideoMediaSource L137 · sourceFor L153 · formatVideoTime L167 · DialogImmersiveMode L177 · SessionVideoView L205 · onResume L216 · onPause L221 · onDestroy L225 · dispose L229 · detachSession L234 · setVideoTrackDisabled L240 · VideoPlayerDialog L248 · showHud L332 · toggleScreenRotation L363 · onIsPlayingChanged L382 · onPlaybackStateChanged L386 · onMediaItemTransition L396 · onVideoSizeChanged L401 · onPlayerError L407 · NuvoxAutoplaySwitch L1568 · NuvoxSettingsRow L1605 · NuvoxSubMenuHeader L1650 · NuvoxQueueBottomButton L1678 · NuvoxSegmentedSeekBar L1709

### [SleepTimerSheet.kt](../app/src/main/java/com/marco/nuvox/ui/components/SleepTimerSheet.kt)

app/src/main/java/com/marco/nuvox/ui/components/SleepTimerSheet.kt

SleepTimerSheet L19

### [Color.kt](../app/src/main/java/com/marco/nuvox/ui/theme/Color.kt)

app/src/main/java/com/marco/nuvox/ui/theme/Color.kt



### [SearchScreen.kt](../app/src/main/java/com/marco/nuvox/ui/theme/SearchScreen.kt)

app/src/main/java/com/marco/nuvox/ui/theme/SearchScreen.kt

SearchFilterTab L96 · MixedSearchCache L107 · SongQuickFilter L112 · HashtagDiscoveryItem L120 · HubTileCovers L133 · GeneratedMixPreview L140 · LiveSessionPreset L146 · SearchScreen L161 · cover L452 · publishHubs L466 · LiveSessionsDiscoverySheet L1584 · SpotifyTopSongResultCard L1768 · SpotifyFastSongRow L1904 · GeneratedMixPreviewSheet L1997 · SpotifyTopFourHubsGrid L2138 · SpotifyQuickBrowseTile L2203 · SpotifyVerticalHashtagCard L2297 · NuvoxSearchBar L2348 · RecentSearchItemRow L2423 · MoodGenreGrid L2498 · CoverCache L2533 · prefs L2541 · get L2547 · put L2560 · MoodGenreCard L2571 · ResponsiveSongCard L2634 · SpotifyPodcastsFeatureCard L2739 · PodcastSearchShowCard L2790 · PodcastEpisodeSearchRow L2858 · SearchStateCache L2956 · toMixedItem L2969 · SearchSuggestionRow L2979 · SearchMixedRow L3021 · SearchCollectionSheet L3125

### [Theme.kt](../app/src/main/java/com/marco/nuvox/ui/theme/Theme.kt)

app/src/main/java/com/marco/nuvox/ui/theme/Theme.kt

NuvoxTheme L24 · accentForeground L46

### [Type.kt](../app/src/main/java/com/marco/nuvox/ui/theme/Type.kt)

app/src/main/java/com/marco/nuvox/ui/theme/Type.kt



### [DominantColor.kt](../app/src/main/java/com/marco/nuvox/ui/util/DominantColor.kt)

app/src/main/java/com/marco/nuvox/ui/util/DominantColor.kt

ArtworkColorCache L37 · get L39 · put L40 · extractDominantColor L49 · rememberDominantColorFromArtwork L71

### [ChunkedHttpDataSource.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ChunkedHttpDataSource.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ChunkedHttpDataSource.kt

ChunkedHttpDataSource L15 · open L21 · openChunk L36 · read L72 · close L90

### [MainActivity.kt](../app-tube/src/main/java/com/marco/nuvoxtube/MainActivity.kt)

app-tube/src/main/java/com/marco/nuvoxtube/MainActivity.kt

MainActivity L100 · onCreate L106 · onNewIntent L153 · acceptLink L159 · onPictureInPictureModeChanged L163 · enterPip L171 · onUserLeaveHint L187 · onDestroy L195 · speedLabel L203 · NuvoxTubeApp L210 · TubeLinkedPlaylistScreen L800 · ShortsSheet L867 · TubeShortsScreen L871 · TubeSearchRow L1124 · TubeTopBar L1166 · TubePlayerScreen L1222 · cleanHtmlDescription L1546 · TubeVideoDescription L1569 · TubeCommentsSection L1684 · TubeCommentRow L1798 · ChannelTabState L1880 · TubeChannelScreen L1888 · loadTab L1919 · ChannelTabMessage L2095 · TubeChannelPlaylistCard L2107 · AudioOnlyArtwork L2141 · TubePlayerSurface L2172 · dispatchTouchEvent L2183 · ActionPill L2208 · TubeMiniPlayer L2239 · TubeBottomBar L2300 · playerProgress L2326 · formatDurationMs L2331 · findActivity L2337 · shareVideo L2346 · openInYouTube L2359 · openTubeLinkSettings L2377

### [TubeAccountStore.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeAccountStore.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeAccountStore.kt

SavedTubeAccount L8 · toProfile L15 · TubeAccountStore L22 · getAccounts L26 · getActiveAccountId L52 · getActiveAccount L54 · setActiveAccountId L61 · findById L69 · migrateLegacySessionIfNeeded L76 · upsertAccount L123 · removeAccount L175 · isSameAccount L187 · saveAccounts L196

### [TubeApp.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeApp.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeApp.kt

TubeApp L14 · onCreate L18 · publishPlayback L27

### [TubeChannelPagination.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeChannelPagination.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeChannelPagination.kt

TubeChannelPagination L5 · append L10 · key L20

### [TubeDownloadFile.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeDownloadFile.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeDownloadFile.kt

tubeDownloadWorkName L21 · legacyTubeSibling L24 · publishTubeDownload L44 · publishTubeMediaToPublicStorage L76 · deleteTubePublicMedia L135

### [TubeDownloadWorker.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeDownloadWorker.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeDownloadWorker.kt

TubeDownloadWorker L51 · doWork L78 · temporal L136 · descargar L261 · updateProgressNotification L273 · combinarPistas L286 · seleccionar L290 · ensureNotificationChannel L337 · createForegroundInfo L358 · showCompletedNotification L381

### [TubeLink.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeLink.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeLink.kt

TubeLink L8 · Video L11 · Playlist L19 · sharedTubeLink L38 · parseTubeLink L52 · parsePlaybackParameters L88 · seconds L99 · orZero L108

### [TubeLinkedCatalog.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkedCatalog.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkedCatalog.kt

TubeLinkedPlaylist L13 · linkedVideo L21 · linkedPlaylist L36 · canonicalPlaylistUrl L68 · moreLinkedPlaylist L70 · loadExternalLink L77 · linkedVideo L88

### [TubeLinkIntent.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkIntent.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkIntent.kt

TubeLinkRequest L5 · toTubeLinkRequest L7

### [TubeLinkTools.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkTools.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeLinkTools.kt

TubeLinkTools L19

### [TubePlaybackService.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubePlaybackService.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubePlaybackService.kt

TubePlaybackService L9 · onCreate L13 · onGetSession L28 · onDestroy L30

### [TubePlayerController.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubePlayerController.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubePlayerController.kt

ExternalPlayback L57 · PlayerUiState L59 · TubePlayerController L94 · SourceKey L157 · PlaybackTiming L158 · removeEldestEntry L166 · httpFactory L171 · getRetryDelayMsFor L193 · onIsPlayingChanged L203 · onVolumeChanged L207 · onPlaybackStateChanged L211 · onPlayerError L227 · onTracksChanged L290 · play L315 · playSelected L319 · playShort L327 · toggleMute L333 · prefetch L342 · cancelPrefetch L364 · preparePlayback L370 · logPlaybackReady L375 · updateFeedRecommendations L388 · publishRecommendations L394 · updatePlaylist L402 · loadedPlaylist L409 · setPlaylist L412 · setAutoplay L417 · skipNext L422 · updateHasNext L424 · advance L436 · findNextInPlaylist L475 · canLikePlayingVideo L493 · selectVideo L497 · playExternal L537 · openExternal L552 · current L558 · probeStreams L592 · retry L612 · togglePlayPause L625 · seekBy L634 · seekTo L643 · toggleSubtitles L655 · setQuality L675 · toggleAudioOnly L708 · setAudioOnly L712 · setPlaybackSpeed L722 · updateSponsorBlock L730 · resetSponsorBlock L750 · stop L756 · release L785 · load L799 · obtainSources L901 · cachedSources L922 · extractSources L926 · invalidateSources L963 · applySources L969 · startMediaSource L993 · buildMediaSource L1042 · createSource L1057 · isForbidden L1107

### [TubePrefs.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubePrefs.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubePrefs.kt

TubePrefs L6

### [TubeSessionStorage.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeSessionStorage.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeSessionStorage.kt

TubeSessionStorage L7

### [TubeSettings.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeSettings.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeSettings.kt

DownloadMode L5 · TubeSettings L11 · downloadAudioOnly L49

### [TubeShortsFeedGenerator.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeShortsFeedGenerator.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeShortsFeedGenerator.kt

TubeShortsFeedGenerator L30 · invalidateSubscriptionDeck L61 · markSeen L67 · markBatchServed L80 · persistSessionSnapshotAsync L100 · trimSeenLocked L112 · loadBatch L120 · buildQueryShortsBatch L242 · drawSubscriptionsForBatch L296 · buildDiscoveryQueriesForBatch L330 · extractInterestQueries L401 · extractTopicKeywords L431 · drawFromDeck L448 · fetchSubscriptionCandidates L479 · fetchDiscoveryCandidates L514 · weightedOrderChannelShorts L550 · asShortCandidate L562 · timedShortsCall L568 · TaggedCandidate L583 · channelKey L607 · assembleMixedBatch L619 · canAccept L634 · accept L643 · interleaveAvoidingConsecutiveCreators L727 · subscriptionKey L796 · mixSeed L800

### [TubeStreamChoice.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeStreamChoice.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeStreamChoice.kt

TubeStreamChoice L5 · chooseTubeStreams L7

### [TubeUpNext.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeUpNext.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeUpNext.kt

playlistPosition L3 · nextRecommendation L9

### [TubeViewModel.kt](../app-tube/src/main/java/com/marco/nuvoxtube/TubeViewModel.kt)

app-tube/src/main/java/com/marco/nuvoxtube/TubeViewModel.kt

FeedMode L40 · LibrarySection L43 · TubeAccountUiState L45 · FeedUiState L55 · TubeViewModel L73 · receiveExternalLink L88 · isCurrentExternalLink L92 · finishExternalLink L94 · initializeAccounts L123 · persistLegacyAccountMetadata L167 · openLogin L175 · closeLogin L179 · onLoginCompleted L183 · switchAccount L217 · activateAccount L228 · removeAccount L254 · syncAccount L288 · logout L396 · removeEldestEntry L424 · ensureLoaded L464 · loadChip L470 · search L474 · setMode L483 · showLibrarySection L494 · clearHistory L499 · deleteDownload L506 · refresh L522 · retry L524 · recordPlayed L531 · markShortSeen L538 · toggleSubscription L545 · unsubscribe L553 · toggleLike L564 · toggleWatchLater L571 · reloadCurrent L581 · load L586 · fetch L657 · browseShorts L682 · loadMoreShorts L701 · loadDownloads L743 · chipVideos L748 · mixedHome L769 · homeSource L833 · subscriptionsFeed L845 · subscriptionUploads L860 · subscriptionSource L877 · logFeedTime L887 · kioskOrSearch L891 · cached L903 · CacheEntry L920

### [TubeAccountCard.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeAccountCard.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeAccountCard.kt

TubeAccountCard L59 · TubeSavedAccountItem L261 · ConfirmTubeLogoutDialog L377

### [TubeDefaultLinksScreen.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeDefaultLinksScreen.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeDefaultLinksScreen.kt

DefaultLinksStatus L66 · inspectDefaultLinks L78 · openDefaultLinksSettings L137 · findLifecycleOwner L158 · TubeDefaultLinksScreen L165 · StatusCard L288 · StepCard L330

### [TubeDownloadSheet.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeDownloadSheet.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeDownloadSheet.kt

TubeDownloadSheet L12 · enqueueTubeDownload L31

### [TubeFeed.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeFeed.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeFeed.kt

TubeFeed L32 · FeedRefreshContainer L176 · TubeShortCard L190 · TubeLibraryTabs L265

### [TubeLoginScreen.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeLoginScreen.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeLoginScreen.kt

isAllowedTubeLoginUrl L59 · TubeLoginScreen L71 · shouldOverrideUrlLoading L155 · onPageStarted L167 · onPageFinished L174

### [TubeSettingsScreen.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSettingsScreen.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSettingsScreen.kt

TubeSettingsScreen L45 · Section L161 · ClearHistoryButton L168 · ConfirmClearHistory L175

### [TubeSheet.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSheet.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSheet.kt

TubeSheet L23 · TubeRow L35 · TubeChoiceSheet L50

### [TubeShortsControls.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeShortsControls.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeShortsControls.kt

ShortsHeader L53 · ShortsActions L98 · ShortsAction L125 · ShortsInfo L146 · ShortsAvatar L190 · ShortsOption L199 · ShortsOptions L202

### [TubeSubscriptionsFeed.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSubscriptionsFeed.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/TubeSubscriptionsFeed.kt

TubeSubscriptionsFeed L37 · SubscriptionChannel L202 · SubscriptionAvatar L213

### [TubeHomeScreen.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/home/TubeHomeScreen.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/home/TubeHomeScreen.kt

TubeHomeScreen L45 · HomeTopBar L164 · SearchRow L212 · CategoryChips L255 · EmptyState L291

### [VideoCard.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/home/VideoCard.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/home/VideoCard.kt

VideoCard L54 · act L197 · VideoCardSkeleton L224

### [TubePlaybackOptions.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/player/TubePlaybackOptions.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/player/TubePlaybackOptions.kt

TubePlaybackOptions L10

### [VideoStage.kt](../app-tube/src/main/java/com/marco/nuvoxtube/ui/player/VideoStage.kt)

app-tube/src/main/java/com/marco/nuvoxtube/ui/player/VideoStage.kt

VideoStage L30

### [NuvoxProjectLinks.kt](../core/src/main/kotlin/com/marco/nuvox/NuvoxProjectLinks.kt)

core/src/main/kotlin/com/marco/nuvox/NuvoxProjectLinks.kt

NuvoxProjectLinks L3

### [ConnectAudioAccess.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectAudioAccess.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectAudioAccess.kt

canReadConnectAudio L19 · onFailure L28 · onResponse L29

### [ConnectLabels.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectLabels.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectLabels.kt

displayText L5 · displayText L18 · formatConnectTime L31

### [ConnectLibrary.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectLibrary.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectLibrary.kt

ConnectLibrary L18 · validated L19 · valid L33 · ConnectLibraryAccess L37 · read L38 · merge L39 · ConnectLibraryStore L42 · read L43 · portable L44 · merge L54 · safe L61 · mergeConnectPlaylists L65

### [ConnectPairing.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectPairing.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectPairing.kt

ConnectEndpoint L18 · fromLan L20 · parse L23 · ConnectPairingNonce L43 · ConnectPairingVote L46 · ConnectPairingApproval L48 · answer L53 · await L58 · pairingSecret L61 · connectPairingCommitment L66 · connectPairingCode L69 · matchesPairingCommitment L77

### [ConnectProtocol.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectProtocol.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectProtocol.kt

ConnectTrack L13 · safe L16 · safeArtwork L25 · ConnectPlayback L36 · safe L46 · ConnectCommand L58 · ConnectResult L80 · ConnectPlayer L84 · snapshot L85 · control L86 · prepareTransfer L87 · pauseForTransfer L88 · ConnectPreparedPlayback L91 · ConnectCall L94 · ConnectAck L97 · ConnectExchange L100 · ConnectHello L109 · ConnectWelcome L112 · validFor L114 · hasTrack L115

### [ConnectSession.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectSession.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectSession.kt

ConnectStatus L16 · ConnectState L18 · ConnectSession L28 · Pending L49 · Prepared L50 · send L57 · request L59 · transferPlayback L73 · enableLibrarySync L97 · syncLibrary L101 · packet L115 · receive L129 · apply L159 · ack L160 · canSync L203 · libraryOperation L205 · status L213 · connected L228 · end L240 · transferIdValid L250 · sameTrackAs L253

### [ConnectTransport.kt](../core/src/main/kotlin/com/marco/nuvox/connect/ConnectTransport.kt)

core/src/main/kotlin/com/marco/nuvox/connect/ConnectTransport.kt

makeKey L49 · certPin L50 · matches L51 · elapsedMs L55 · deviceName L56 · isConnectLanAddress L58 · ConnectTicket L62 · encode L68 · parse L75 · parse L77 · ConnectFrames L94 · read L98 · write L104 · closeQuietly L113 · limitTls L115 · ConnectHostIdentity L119 · ConnectHost L121 · answer L134 · close L138 · interruptTransport L145 · serve L149 · approveInvitation L241 · open L280 · openOn L293 · ConnectClient L316 · answer L342 · close L346 · connect L352 · compareWithDesktop L438 · pairingTls L464 · getAcceptedIssuers L466 · checkClientTrusted L467 · checkServerTrusted L470 · discovered L485

### [AlbumsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/AlbumsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/AlbumsStore.kt

SavedAlbum L16 · AlbumsStore L25 · ds L28 · getSavedAlbums L31 · isSaved L44 · saveAlbum L49 · removeAlbum L64 · toggleAlbumSaved L78

### [ArtistsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/ArtistsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/ArtistsStore.kt

FollowedArtist L12 · ArtistsStore L18 · ds L22 · getFollowedArtists L24 · toggleFollow L36 · unfollow L53 · restoreArtists L66

### [AudioContainerInspector.kt](../core/src/main/kotlin/com/marco/nuvox/data/AudioContainerInspector.kt)

core/src/main/kotlin/com/marco/nuvox/data/AudioContainerInspector.kt

AudioContainerFormat L6 · AudioContainerInspector L19 · detect L23 · detect L43

### [CatalogCountry.kt](../core/src/main/kotlin/com/marco/nuvox/data/CatalogCountry.kt)

core/src/main/kotlin/com/marco/nuvox/data/CatalogCountry.kt

catalogCountryCode L7 · catalogLanguage L10

### [Channelsstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Channelsstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Channelsstore.kt

FollowedChannel L16 · ChannelsStore L23 · ds L27 · getFollowedChannels L29 · follow L41 · toggleFollow L54 · unfollow L71

### [DownloadsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/DownloadsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/DownloadsStore.kt

DownloadedSong L12 · DownloadsStore L28 · ds L36 · getDownloads L38 · addDownload L49 · restoreDownload L53 · writeDownload L56 · deleteDownloadedFile L74 · removeDownload L94 · removePlaylistDownloads L105

### [DownloadStatus.kt](../core/src/main/kotlin/com/marco/nuvox/data/DownloadStatus.kt)

core/src/main/kotlin/com/marco/nuvox/data/DownloadStatus.kt

DownloadStatus L8 · markStart L18 · markEnd L25

### [DuplicatesDetector.kt](../core/src/main/kotlin/com/marco/nuvox/data/DuplicatesDetector.kt)

core/src/main/kotlin/com/marco/nuvox/data/DuplicatesDetector.kt

DuplicatesDetector L16 · normalize L35 · detectGroups L61 · isDuplicate L71 · detectGroupsSimple L96 · detectInFavorites L147

### [Episodeprogressstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Episodeprogressstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Episodeprogressstore.kt

EpisodeProgress L16 · EpisodeProgressStore L59 · ensureLoaded L76 · progressFlow L110 · get L115 · registerPodcastEpisodes L125 · save L147 · updateMetadata L199 · markFinished L221 · clearAll L235 · put L244 · serialize L262 · parse L272

### [FavoritesStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/FavoritesStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/FavoritesStore.kt

FavoriteSong L13 · toSearchResult L22 · toFavoriteSong L34 · FavoritesStore L45 · ds L46 · getFavorites L50 · toggleFavorite L61 · removeFavorites L75 · restoreFavorites L85

### [Followedepisodesfeed.kt](../core/src/main/kotlin/com/marco/nuvox/data/Followedepisodesfeed.kt)

core/src/main/kotlin/com/marco/nuvox/data/Followedepisodesfeed.kt

FeedEpisode L31 · asSearchResult L41 · FollowedEpisodesFeed L53 · CachedLatest L60 · load L66 · fetchLatest L107 · unitMs L145 · approxPublishedAtMs L156 · build L176

### [KeyValueStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/KeyValueStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/KeyValueStore.kt

KeyValueEditor L27 · putString L28 · putBoolean L29 · remove L30 · clear L32 · KeyValueStore L35 · getString L36 · getBoolean L37 · getAllStrings L39 · edit L41 · KeyValueStores L51 · get L60 · fileStore L70 · JsonFileKeyValueStore L76 · load L81 · getString L100 · getBoolean L105 · getAllStrings L110 · edit L114 · putString L119 · putBoolean L120 · remove L121 · clear L122 · save L132

### [LibraryBackup.kt](../core/src/main/kotlin/com/marco/nuvox/data/LibraryBackup.kt)

core/src/main/kotlin/com/marco/nuvox/data/LibraryBackup.kt

LibraryExport L18 · LibraryImportResult L29 · Success L30 · summary L40 · Error L48 · LibraryBackup L56 · exportLibrary L60 · importLibrary L81 · restore L94 · decodeBackup L123 · decodeLegacyList L144

### [LibraryJson.kt](../core/src/main/kotlin/com/marco/nuvox/data/LibraryJson.kt)

core/src/main/kotlin/com/marco/nuvox/data/LibraryJson.kt

libraryListOrNull L7

### [MusicFileDownloader.kt](../core/src/main/kotlin/com/marco/nuvox/data/MusicFileDownloader.kt)

core/src/main/kotlin/com/marco/nuvox/data/MusicFileDownloader.kt

MusicFileDownloader L24 · applyHeaders L34 · descargar L66 · descargar L72 · DownloadTooLargeException L87 · readResponse L90 · descargarPorChunks L97 · descargarChunk L156 · descargarSimple L192 · guardarCompleto L202

### [Newrelease.kt](../core/src/main/kotlin/com/marco/nuvox/data/Newrelease.kt)

core/src/main/kotlin/com/marco/nuvox/data/Newrelease.kt

NewRelease L9

### [Newreleasesstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Newreleasesstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Newreleasesstore.kt

NewReleasesStore L25 · ds L26 · getNewReleases L38 · getLastRunEpochMs L48 · recordFetchedReleases L56

### [NuvoxDataStores.kt](../core/src/main/kotlin/com/marco/nuvox/data/NuvoxDataStores.kt)

core/src/main/kotlin/com/marco/nuvox/data/NuvoxDataStores.kt

NuvoxDataStores L25 · get L35 · resolveDir L45 · androidDatastoreDir L53

### [NuvoxLog.kt](../core/src/main/kotlin/com/marco/nuvox/data/NuvoxLog.kt)

core/src/main/kotlin/com/marco/nuvox/data/NuvoxLog.kt

NuvoxLog L13 · d L17

### [OkHttpAwait.kt](../core/src/main/kotlin/com/marco/nuvox/data/OkHttpAwait.kt)

core/src/main/kotlin/com/marco/nuvox/data/OkHttpAwait.kt

awaitText L12 · awaitResponse L16 · onFailure L19 · onResponse L23

### [OkHttpDownloaderImpl.kt](../core/src/main/kotlin/com/marco/nuvox/data/OkHttpDownloaderImpl.kt)

core/src/main/kotlin/com/marco/nuvox/data/OkHttpDownloaderImpl.kt

OkHttpDownloaderImpl L15 · execute L19 · cancellableExtraction L54 · RequestScope L70 · attach L75 · detach L81 · cancel L86

### [Pinsstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Pinsstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Pinsstore.kt

PinnedItemType L14 · PinnedItem L17 · toSearchResult L27 · PinResult L38 · PinsStore L40 · ds L44 · getPins L46 · togglePin L64 · isPinned L98

### [PlaylistsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/PlaylistsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/PlaylistsStore.kt

Playlist L14 · PlaylistsStore L21 · ds L22 · getPlaylists L27 · createPlaylist L39 · createLocalPlaylist L43 · renamePlaylist L47 · movePlaylist L54 · validatedName L63 · editPlaylists L67 · deduplicatePlaylists L75 · addSongsToPlaylist L91 · saveNewPlaylist L107 · createMixPlaylistFromSong L125 · generatePlaylistFromSong L155 · addSongToPlaylist L165 · removeSongFromPlaylist L185 · removeSongsFromPlaylist L201 · deletePlaylist L218 · mergeConnectPlaylists L229 · restorePlaylists L239

### [PlayStatsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/PlayStatsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/PlayStatsStore.kt

PlayStat L19 · PlayStatsStore L30 · init L38 · load L45 · persist L61 · recordPlay L75 · getAll L92 · getTopSongs L97 · getTopArtists L105 · getTotalListenedMs L117 · clearAll L124 · getFavoritesNotPlayedSince L135 · getUnplayedFavorites L152 · getHiddenGemFavorites L164

### [Podcastdiscovery.kt](../core/src/main/kotlin/com/marco/nuvox/data/Podcastdiscovery.kt)

core/src/main/kotlin/com/marco/nuvox/data/Podcastdiscovery.kt

PodcastIdeaSection L25 · PodcastSearchResults L30 · PodcastDiscovery L35 · buildContext L62 · postJson L70 · collectObjects L99 · runTexts L112 · cleanSubtitle L122 · thumbnailOf L129 · podcastBrowseId L144 · parseResponsive L151 · parseTwoRow L174 · parseAnyPodcastEntry L191 · searchPodcasts L197 · runSearch L208 · searchPodcastsAndEpisodes L241 · parseEpisode L286 · parseMultiRowEpisode L343 · runSearchExtended L383 · CachedIdeas L431 · getPodcastIdeas L441 · fetchIdeas L476

### [Podcastsstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Podcastsstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Podcastsstore.kt

FollowedPodcast L17 · PodcastsStore L25 · ds L26 · getFollowedPodcasts L31 · upscaledCover L42 · restorePodcasts L47 · follow L62 · toggleFollow L76 · unfollow L94 · updateThumbnail L108

### [Queuestore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Queuestore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Queuestore.kt

QueueStore L18 · ds L24 · RestoredState L26 · encodeQueueJson L33 · decodeQueueJson L51 · save L79 · saveCursor L100 · restore L117 · clear L135

### [RecentSong.kt](../core/src/main/kotlin/com/marco/nuvox/data/RecentSong.kt)

core/src/main/kotlin/com/marco/nuvox/data/RecentSong.kt

RecentSong L6 · toSearchResult L14

### [RecentsStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/RecentsStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/RecentsStore.kt

RecentsStore L29 · nameFor L38 · dsFor L42 · legacyDs L45 · dsForProfile L48 · decode L51 · ProfileKey L61 · setActiveProfile L68 · currentProfile L76 · migrateLegacyInto L79 · getRecents L95 · addRecent L105 · restoreRecents L115 · clearRecents L132 · clearGuestRecents L140 · clearAccountRecents L146

### [SearchDiscoveryCatalog.kt](../core/src/main/kotlin/com/marco/nuvox/data/SearchDiscoveryCatalog.kt)

core/src/main/kotlin/com/marco/nuvox/data/SearchDiscoveryCatalog.kt

SearchDiscoveryCatalog L23 · ExploreHubKind L25 · ExploreHubSpec L27 · HashtagDiscoverySpec L36 · PodcastCategorySpec L42 · PodcastCategoryGroupSpec L50 · AudiobookCategorySpec L55 · FeaturedAudiobookPreviewSpec L62 · AudiobookCategoryCatalog L70 · LiveSessionPresetSpec L76 · LiveConcertEventSpec L82 · LiveVenueSpec L90 · SearchFilterCategory L96 · SongQuickFilterKind L108 · PodcastRankMovement L116 · PodcastChartEntry L118 · localPodcastQuery L166 · podcastGroup L168 · resolveMoodAccentColor L524 · filterSongsByQuickFilter L550 · filterMoodCategories L563 · buildAudiobookSearchQueries L579 · buildLiveSessionSearchQueries L590 · searchAudiobooks L600 · AudiobookLoadResult L613 · Success L614 · Empty L615 · Error L616 · AudiobookLoadException L619 · CachedShelf L627 · clearAudiobookCache L630 · preferLongAudiobooks L636 · sanitizeDiagnosticText L648 · loadAudiobookShelf L658 · attempt L686 · searchAudiobooksInCategory L733 · loadAudiobookCategoryCatalog L746 · list L757 · searchLiveSessions L768 · searchLiveSessionPreset L779 · fetchPodcastChart L786 · tryFetchPodcastChartEndpoint L837 · parsePodcastChartJson L868

### [SearchHistoryStore.kt](../core/src/main/kotlin/com/marco/nuvox/data/SearchHistoryStore.kt)

core/src/main/kotlin/com/marco/nuvox/data/SearchHistoryStore.kt

SearchHistoryStore L10 · ds L15 · getRecentSearches L17 · addSearch L28 · removeSearch L44 · clearSearches L57

### [Searchrecentsstore.kt](../core/src/main/kotlin/com/marco/nuvox/data/Searchrecentsstore.kt)

core/src/main/kotlin/com/marco/nuvox/data/Searchrecentsstore.kt

SearchRecentsStore L30 · nameFor L39 · dsFor L45 · decode L48 · getRecents L58 · addRecent L64 · addRecentInBackground L74 · removeRecent L86 · removeRecentInBackground L94 · clearRecents L107 · clearProfile L110

### [SearchResult.kt](../core/src/main/kotlin/com/marco/nuvox/data/SearchResult.kt)

core/src/main/kotlin/com/marco/nuvox/data/SearchResult.kt

SearchResult L4

### [SearchUpdates.kt](../core/src/main/kotlin/com/marco/nuvox/data/SearchUpdates.kt)

core/src/main/kotlin/com/marco/nuvox/data/SearchUpdates.kt

SearchUpdate L12 · searchUpdates L18

### [SessionStorage.kt](../core/src/main/kotlin/com/marco/nuvox/data/SessionStorage.kt)

core/src/main/kotlin/com/marco/nuvox/data/SessionStorage.kt

SessionStorage L8 · getString L9 · putString L10 · remove L11

### [SharedSongSearch.kt](../core/src/main/kotlin/com/marco/nuvox/data/SharedSongSearch.kt)

core/src/main/kotlin/com/marco/nuvox/data/SharedSongSearch.kt

SharedSongSearch L12 · songTitle L25 · isGoogleDomain L34 · searchQuery L39 · canFetch L42 · parseSharedSong L50 · resolveSharedGoogleSong L58 · resolveSharedGoogleSong L60

### [SponsorBlockApi.kt](../core/src/main/kotlin/com/marco/nuvox/data/SponsorBlockApi.kt)

core/src/main/kotlin/com/marco/nuvox/data/SponsorBlockApi.kt

SponsorSegment L16 · contains L21 · skipTarget L23 · spanishLabel L26 · fetchSponsorBlockSegments L38

### [Spotifylinkresolver.kt](../core/src/main/kotlin/com/marco/nuvox/data/Spotifylinkresolver.kt)

core/src/main/kotlin/com/marco/nuvox/data/Spotifylinkresolver.kt

findSharedSpotifySong L10 · SpotifyLinkResolver L24 · extractTrackId L32 · looksLikeSpotifyTrack L36 · resolve L39 · httpGet L59 · followRedirects L90 · metaContent L105

### [SpotifyPlaylistImporter.kt](../core/src/main/kotlin/com/marco/nuvox/data/SpotifyPlaylistImporter.kt)

core/src/main/kotlin/com/marco/nuvox/data/SpotifyPlaylistImporter.kt

SpotifyPlaylistImport L23 · SpotifyPlaylistTrack L30 · SpotifyPlaylistEmbed L31 · SpotifyPlaylistImporter L33 · extractPlaylistId L49 · isShortLink L51 · spotifyUrls L53 · playlistId L60 · resolveShortLink L63 · resolveShortLink L65 · importPlaylist L81 · spotifyRequest L126 · parseEmbed L129 · obj L152 · string L154

### [UpdateChecker.kt](../core/src/main/kotlin/com/marco/nuvox/data/UpdateChecker.kt)

core/src/main/kotlin/com/marco/nuvox/data/UpdateChecker.kt

AppUpdateInfo L27 · UpdatePlatform L34 · UpdateResult L40 · Available L41 · UpToDate L42 · Failed L43 · UpdateChecker L46 · startupNotice L57 · checkAtStartup L59 · checkNow L77 · closeStartupNotice L92 · dismiss L96 · store L117 · dismissedKey L118 · fetchManifest L121 · parseManifest L131 · manifestString L152 · compareVersions L159 · isAfterDismissal L161 · parseVersion L168 · SemanticVersion L175 · compareTo L176 · compareNumeric L198

### [YouTubePlaylistImporter.kt](../core/src/main/kotlin/com/marco/nuvox/data/YouTubePlaylistImporter.kt)

core/src/main/kotlin/com/marco/nuvox/data/YouTubePlaylistImporter.kt

YouTubePlaylistImport L14 · YouTubePlaylistImporter L20 · importPlaylist L26 · importPlaylist L32 · canonicalPlaylistUrl L68 · importWithNewPipe L74 · toImportSong L117

### [YouTubePlaylistLink.kt](../core/src/main/kotlin/com/marco/nuvox/data/YouTubePlaylistLink.kt)

core/src/main/kotlin/com/marco/nuvox/data/YouTubePlaylistLink.kt

YouTubePlaylistLink L5 · browseId L12 · parse L17

### [YTMusicApi.kt](../core/src/main/kotlin/com/marco/nuvox/data/YTMusicApi.kt)

core/src/main/kotlin/com/marco/nuvox/data/YTMusicApi.kt

ArtistAlbum L45 · ArtistDetails L52 · MoodGenreCategory L65 · MoodGenreSection L72 · MoodPlaylist L77 · PlaylistHeader L85 · AlbumOrPlaylistDetails L96 · SongAlbumInfo L102 · SongCreditRole L109 · SongCredits L114 · HomeItemType L130 · HomeSectionLayout L132 · HomeItem L134 · HomeSection L146 · HomeFilterChip L153 · ExploreShortcut L160 · ExploreFeed L167 · SubtitlePlaybackTrack L175 · VideoPlaybackCandidate L182 · VideoPlaybackSources L190 · PodcastResult L204 · PodcastEpisode L211 · PodcastChannelDetails L220 · PodcastEpisodesPage L228 · SearchKind L235 · MixedSearchItem L243 · YTMusicApi L253 · currentCatalogCountry L267 · updateCatalogCountry L269 · buildContext L284 · getProfilePhotoUrl L323 · getSessionCookie L334 · getHomeFilterChips L336 · storageFor L341 · cacheProfilePhotoUrl L346 · httpGet L358 · restoreSession L389 · loginWithCookie L405 · loginWithCookies L409 · logout L429 · isLoggedIn L445 · unescapeJsPostMessagePayload L449 · tryFetchProfilePhotoViaListAccounts L456 · refreshProfilePhoto L514 · fetchProfilePhotoViaAccountMenu L524 · AccountProfile L540 · verifyAccountSession L543 · normalizeProfilePhotoUrl L562 · extractSapisid L572 · buildAuthHeader L577 · postJson L586 · searchSongs L643 · searchAudiobookVideos L659 · runSearchShelf L664 · searchPlaylists L735 · durationTextToSeconds L867 · formatTotalSecondsForHeader L874 · stripAccents L886 · canonicalToken L890 · searchTokens L897 · tokenMatches L904 · relevanceScore L912 · relevanceBucket L943 · relevanceOf L952 · rankByRelevance L954 · postSearchBody L975 · getSearchSuggestions L993 · getLastSuggestedDirectItems L1047 · searchUniversal L1050 · searchMixed L1146 · searchByKind L1148 · interleaveByPattern L1152 · ParsedSearch L1171 · parseSearchSections L1173 · parseSearchEpisodeMultiRow L1231 · parseTopCard L1265 · parseSearchListItem L1290 · buildSearchItem L1323 · isExplicitItem L1433 · CachedAudioUrl L1444 · AudioCacheKey L1446 · clearAudioUrlCache L1449 · extractExpireEpoch L1454 · preferOriginalAudio L1469 · reportAudioUrlRejected L1486 · clearRejectedAudioAttempts L1500 · urlParam L1508 · pickAudioStream L1511 · getAudioUrl L1521 · getDownloadAudioUrl L1536 · extractAudioUrlFromNewPipe L1543 · extractAudioUrlFallbackInnertube L1606 · InnertubeClient L1612 · Stream L1659 · extractAudioUrlFallbackInnertube L1811 · isLiveStreamUrl L1874 · extractVideoFallback L1885 · getVideoSources L1972 · extractVideoSourcesFromNewPipe L1975 · getArtistDetails L2109 · getLatestReleasesForArtists L2132 · debugLogPlaylistBrowse L2177 · getAlbumTracks L2195 · getAlbumOrPlaylistDetails L2203 · getAlbumOrPlaylistDetails L2209 · fetchPlaylistContinuation L2370 · findPlaylistShelf L2384 · collectPlaylistTracks L2398 · extractPlaylistContinuationToken L2426 · playlistContinuationShelf L2438 · parsePlaylistTracks L2449 · sanitizeFallbackArtist L2488 · extractDurationFromListItem L2511 · looksLikePlayCountOrViews L2530 · isArtistPageType L2550 · extractArtistFromFlexColumns L2553 · flushSegment L2592 · parsePlaylistHeader L2636 · extractRunTexts L2726 · browseIdIfArtist L2737 · findArtistBrowseId L2745 · extractThumbnailUrl L2792 · isWideThumbnail L2812 · findFirstObjectByKey L2823 · findAllObjectsByKey L2843 · parseArtistDetails L2860 · pageTypeOf L2974 · getSongAlbum L2979 · getSongCredits L3069 · formatViewCount L3235 · parseDescriptionCredits L3286 · getRelatedSongs L3322 · generatePlaylistFromSong L3433 · diversify L3450 · normalizeTitle L3473 · extractVideoId L3491 · colorForCategory L3518 · findAllLongColorValues L3524 · getMoodsAndGenres L3544 · parseMoodCategory L3610 · getMoodCategoryPlaylists L3630 · fetchMoodCategoryPlaylistsFromNetwork L3641 · getHomeFeedByChip L3720 · getHomeFeed L3754 · enrichAuthenticatedHomeFeed L3796 · fetchPersonalLibrarySection L3881 · enrichGuestHomeFeed L3938 · deduplicateHomeSections L4077 · CachedHomeFeed L4106 · getHomeFeedCached L4117 · HomeFeedPage L4147 · fetchHomeSectionsPage L4154 · parseHomeChips L4235 · extractContinuationToken L4253 · findAllExactStringKeys L4274 · parseHomeSectionContents L4292 · extractSectionHeaderTitle L4347 · parseHomeCarouselSection L4380 · parseHomeShelfSection L4412 · parseHomeCardShelfSection L4443 · parseHomeGridSection L4507 · isSubtitleConnector L4534 · joinSubtitleTexts L4537 · extractMeaningfulSubtitle L4548 · parseHomeItem L4581 · getExploreFeed L4813 · CachedExploreFeed L4896 · getExploreFeedCached L4901 · getChartsFeed L4917 · parsePodcastEpisodeMultiRow L4963 · parsePodcastEpisodeResponsive L5034 · extractShelfContinuationToken L5059 · getPodcastChannelDetails L5070 · getPodcastEpisodesPage L5139

### [AudioQuality.kt](../core/src/main/kotlin/com/marco/nuvox/player/AudioQuality.kt)

core/src/main/kotlin/com/marco/nuvox/player/AudioQuality.kt

AudioQuality L3 · rank L8

### [EqualizerCurve.kt](../core/src/main/kotlin/com/marco/nuvox/player/EqualizerCurve.kt)

core/src/main/kotlin/com/marco/nuvox/player/EqualizerCurve.kt

BuiltInEqualizerPreset L16 · mapEqualizerBands L85 · recommendedHeadroomPreampMb L117 · interpolate L122

### [LyricsLanguageGuard.kt](../core/src/main/kotlin/com/marco/nuvox/player/LyricsLanguageGuard.kt)

core/src/main/kotlin/com/marco/nuvox/player/LyricsLanguageGuard.kt

LyricsLanguageGuard L9 · hasNonLatinScript L64 · sanitizeSyncedLines L71 · isLyricsLanguageCompatible L94 · isResultLanguageCompatible L144 · expectsSpanishLyrics L172 · isPredominantlyCjkOrNonLatin L182

### [LyricsProviders.kt](../core/src/main/kotlin/com/marco/nuvox/player/LyricsProviders.kt)

core/src/main/kotlin/com/marco/nuvox/player/LyricsProviders.kt

LyricsCandidate L17 · buildCandidatePreview L28 · LyricsProvider L37 · fetch L39 · SimpMusicLyricsProvider L51 · fetch L58 · fetchByVideoId L89 · search L122 · searchCandidates L191 · extractEntries L257 · chooseDirectVideoEntry L276 · chooseSearchEntry L302 · parseSimpMusicEntry L345 · nonBlank L363 · KuGouLyricsProvider L373 · fetch L382 · fetch L389 · searchCandidates L457 · rankKuGouCandidates L511 · downloadKuGouLrc L555 · YouTubeMusicLyricsProvider L622 · fetch L631 · webRemixContext L698 · extractLyricsBrowseId L710 · parseBrowseLyricsResponse L738 · findJsonObjectByKey L774 · findJsonArrayByKey L793

### [Lyricsrepository.kt](../core/src/main/kotlin/com/marco/nuvox/player/Lyricsrepository.kt)

core/src/main/kotlin/com/marco/nuvox/player/Lyricsrepository.kt

LyricLine L22 · LyricsResult L24 · Synced L25 · PlainOnly L26 · NotFound L27 · Error L28 · LyricsMatchPolicy L31 · LyricsKey L40 · LyricsCache L48 · Entry L52 · removeEldestEntry L55 · LyricsRepository L80 · cached L96 · selectManualLyrics L112 · defaultCandidateQuery L134 · searchLyricsCandidates L145 · searchLrcLibCandidates L195 · fetchLyrics L236 · orchestrateProviders L290 · fetchEditFallback L337 · orchestrateFallbackSearch L379 · runProviderSafely L412 · fetchFromLrcLib L420 · buildQueryVariants L507 · buildEditFallbackVariants L553 · buildNoArtistEditVariants L594 · isSpecificBaseTitle L619 · stripEditSuffixes L626 · looksLikeEditOrDjTrack L652 · buildArtistQueryHints L656 · chooseCandidate L686 · chooseCandidate L694 · candidateScore L719 · scoreMetadataMatch L742 · artistsCompatible L789 · splitArtistSegments L802 · normalizeArtistSegment L809 · parseTrack L812 · nonBlankText L820 · parseLrc L826 · currentLineIndex L850 · cleanTitle L901 · trimTitleEdges L913 · cleanArtist L922 · normalize L928 · key L932 · request L941 · serviceError L951

### [LyricsTranslation.kt](../core/src/main/kotlin/com/marco/nuvox/player/LyricsTranslation.kt)

core/src/main/kotlin/com/marco/nuvox/player/LyricsTranslation.kt

LyricsDisplayMode L15 · lyricsLanguageName L19 · LyricsTranslationEngine L23 · detectLanguage L26 · translateLines L27 · LyricsTranslationUnavailable L30 · LyricsTranslationResult L32 · Ready L33 · Unavailable L34 · TranslatedLyrics L37 · displayLine L38 · displayPlain L47 · LyricsTranslator L52 · clearCache L57 · translate L61 · translateLocked L76 · cacheKey L109 · LyricsTranslationCache L120 · Entry L127 · clear L132 · read L139 · write L154 · bestEffort L180

### [PlaybackLevels.kt](../core/src/main/kotlin/com/marco/nuvox/player/PlaybackLevels.kt)

core/src/main/kotlin/com/marco/nuvox/player/PlaybackLevels.kt

replayGainVolume L11 · transitionHalfMillis L18 · transitionVolume L22 · crossfadeOverlapMillis L29 · equalPowerFadeOut L36 · equalPowerFadeIn L39

### [Queuepersistencemanager.kt](../core/src/main/kotlin/com/marco/nuvox/player/Queuepersistencemanager.kt)

core/src/main/kotlin/com/marco/nuvox/player/Queuepersistencemanager.kt

QueuePersistenceManager L22 · Snapshot L33 · latestPending L59 · seedRestoredQueue L66 · writeToDisk L70 · requestSave L102

### [RepeatMode.kt](../core/src/main/kotlin/com/marco/nuvox/player/RepeatMode.kt)

core/src/main/kotlin/com/marco/nuvox/player/RepeatMode.kt

RepeatMode L5

### [Similarsongsengine.kt](../core/src/main/kotlin/com/marco/nuvox/player/Similarsongsengine.kt)

core/src/main/kotlin/com/marco/nuvox/player/Similarsongsengine.kt

SimilarSongsEngine L17 · smartMixSeed L18 · smartMixQueue L21 · generateMixRelatedSongs L34 · generate L44 · rank L62 · artistKey L106 · trackKey L108 · readLibrary L110

### [SmartPlaylistsProvider.kt](../core/src/main/kotlin/com/marco/nuvox/player/SmartPlaylistsProvider.kt)

core/src/main/kotlin/com/marco/nuvox/player/SmartPlaylistsProvider.kt

SmartPlaylistsProvider L15 · mostPlayed L20 · weeklyMostPlayed L31 · recentlyAdded L41 · recentlyPlayed L51 · notPlayedRecently L58 · unplayedFavorites L66 · hiddenGems L73 · labelFor L91 · emojiFor L102

### [Smartradioprovider.kt](../core/src/main/kotlin/com/marco/nuvox/player/Smartradioprovider.kt)

core/src/main/kotlin/com/marco/nuvox/player/Smartradioprovider.kt

SmartRadioProvider L26 · fetchCandidates L27

### [PlatformLog.kt](../core/src/main/kotlin/com/marco/nuvox/util/PlatformLog.kt)

core/src/main/kotlin/com/marco/nuvox/util/PlatformLog.kt

LogSink L8 · d L9 · w L10 · e L11 · PlatformLog L14 · d L18 · w L20 · e L23 · StdoutLogSink L28 · d L29 · w L33 · e L38

### [Synchronizedcache.kt](../core/src/main/kotlin/com/marco/nuvox/util/Synchronizedcache.kt)

core/src/main/kotlin/com/marco/nuvox/util/Synchronizedcache.kt

SynchronizedCache L15 · KeyLock L26 · getOrPut L47 · invalidate L89 · clear L95 · trimToCapacityLocked L101

### [ShortsFeed.kt](../core/src/main/kotlin/com/marco/nuvoxtube/ShortsFeed.kt)

core/src/main/kotlin/com/marco/nuvoxtube/ShortsFeed.kt

prioritizedShorts L10 · loadShortsChannels L27

### [SubscriptionFeed.kt](../core/src/main/kotlin/com/marco/nuvoxtube/SubscriptionFeed.kt)

core/src/main/kotlin/com/marco/nuvoxtube/SubscriptionFeed.kt

relativeAgeMinutes L9 · subscriptionAgeMinutes L33 · SubscriptionFeedFilter L37 · filterSubscriptionFeed L44 · orderSubscriptionFeed L60

### [TubeChannelModels.kt](../core/src/main/kotlin/com/marco/nuvoxtube/TubeChannelModels.kt)

core/src/main/kotlin/com/marco/nuvoxtube/TubeChannelModels.kt

TubeChannelTab L7 · TubeChannelItem L13 · Video L16 · Playlist L20 · TubeChannelPage L28 · mapChannelTabs L30

### [TubeLibrary.kt](../core/src/main/kotlin/com/marco/nuvoxtube/TubeLibrary.kt)

core/src/main/kotlin/com/marco/nuvoxtube/TubeLibrary.kt

TubeSubscription L10 · matches L15 · matches L17 · TubeLibrary L30 · subscriptions L40 · unsubscribe L43 · isSubscribed L47 · toggleSubscription L54 · likedVideos L78 · isLiked L80 · toggleLike L83 · watchLater L99 · toggleWatchLater L101 · history L113 · recordHistory L116 · downloads L124 · saveDownload L126 · forgetDownload L130 · clearHistory L134 · mergeSubscriptions L140 · mergeLikedVideos L154 · mergeWatchLater L160 · mergeHistory L166 · decodeList L172 · writeList L177

### [TubeModels.kt](../core/src/main/kotlin/com/marco/nuvoxtube/TubeModels.kt)

core/src/main/kotlin/com/marco/nuvoxtube/TubeModels.kt

TubeVideo L18 · toTubeVideo L64 · toTubeVideo L75 · toSearchResult L86 · toTubeVideo L97 · toTubeVideo L106 · formatDurationSeconds L116

### [TubeRecommendations.kt](../core/src/main/kotlin/com/marco/nuvoxtube/TubeRecommendations.kt)

core/src/main/kotlin/com/marco/nuvoxtube/TubeRecommendations.kt

rankTubeHome L4 · channelKey L19

### [YouTubeAccountApi.kt](../core/src/main/kotlin/com/marco/nuvoxtube/YouTubeAccountApi.kt)

core/src/main/kotlin/com/marco/nuvoxtube/YouTubeAccountApi.kt

TubeAccountProfile L26 · TubeAccountSyncResult L32 · YouTubeAccountApi L56 · syncAll L74 · section L75 · fetchAccountProfile L99 · fetchSubscriptions L108 · collectChannels L113 · fetchBrowseVideos L136 · collectVideos L141 · postInnerTube L163 · buildSapisidHash L201 · extractCookieValue L212 · parseSubscription L220 · parseVideo L239 · extractChannelUrl L273 · extractLastThumbnail L285 · extractText L294 · findFirstObject L302 · parseDurationSeconds L311

### [YouTubeCommentsApi.kt](../core/src/main/kotlin/com/marco/nuvoxtube/YouTubeCommentsApi.kt)

core/src/main/kotlin/com/marco/nuvoxtube/YouTubeCommentsApi.kt

TubeComment L11 · TubeCommentsPage L29 · YouTubeCommentsApi L41 · removeEldestEntry L54 · removeEldestEntry L60 · removeEldestEntry L65 · removeEldestEntry L70 · fetchComments L73 · fetchMoreComments L85 · fetchCommentsFromNetwork L122 · fetchReplies L167 · toTubeComment L187 · formatLikes L231 · compact L237 · htmlToPlainText L245

### [YouTubeSearchApi.kt](../core/src/main/kotlin/com/marco/nuvoxtube/YouTubeSearchApi.kt)

core/src/main/kotlin/com/marco/nuvoxtube/YouTubeSearchApi.kt

TubeVideoDetails L32 · YouTubeSearchApi L56 · inTubeLocale L66 · searchVideos L78 · searchShorts L90 · discoverShorts L108 · shortsSearchCandidates L154 · findSubscribedChannel L161 · shortsSource L170 · inShortsLocale L182 · channelVideos L188 · channelShorts L198 · channelTabExtractor L210 · channelTabs L215 · channelTabPage L222 · kioskVideos L256 · videoPages L262 · videoDetails L286 · relatedVideos L331 · extractVideoId L335 · toTubeVideo L338 · relativeSpanishDate L370 · formatPublishedAge L376 · plural L393 · formatViewCount L396 · formatSubscriberCount L407 · formatCompactCount L413 · compact L423 · normalizedTitle L431 · logError L437

### [DesktopAppearance.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopAppearance.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopAppearance.kt

DesktopPalette L21 · icon L52 · DesktopIcon L66

### [DesktopBundledApertium.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopBundledApertium.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopBundledApertium.kt

DesktopBundledApertium L14 · hasMode L15 · translate L24 · translateFile L45 · pipeline L69 · model L70 · stage L71 · supports L97

### [DesktopEqualizer.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopEqualizer.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopEqualizer.kt

desktopAudioFilters L27

### [DesktopFactoryReset.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopFactoryReset.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopFactoryReset.kt

DesktopResetDownload L15 · DesktopResetResult L17 · resetDesktopData L34 · attempt L43 · isOwnedDirectory L105 · deleteOwnedFile L108 · clearOwnedFlatDirectory L114 · resetFile L122 · reopenForDesktopReset L125 · completePendingDesktopReset L159

### [DesktopLayoutPreferences.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLayoutPreferences.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLayoutPreferences.kt

DesktopColorMode L15 · DesktopSidebarMode L16 · DesktopMiniSkin L17 · DesktopSidebarState L18 · isExpanded L21 · toggle L25 · restoredDesktopBounds L30 · DesktopLayoutPreferences L44 · saveLastSection L78 · reset L91 · preference L102 · getValue L103 · setValue L106

### [DesktopLogo.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLogo.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLogo.kt

DesktopLogo L8 · readDesktopLogo L15 · saveDesktopLogo L20

### [DesktopLyricsControls.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLyricsControls.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLyricsControls.kt

DesktopLyricsControls L24 · DesktopLyricsMenu L61

### [DesktopLyricsTranslation.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLyricsTranslation.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopLyricsTranslation.kt

DesktopLyricsTranslation L22 · detectLanguage L33 · translateLines L36 · resolveBundledApertiumRoot L54 · absoluteFile L55 · runApertium L70 · ApertiumCommand L108 · apertiumCommand L110 · translatePortable L130 · callApertium L150 · desktopLyricsCacheDirectory L179

### [DesktopMediaDownloads.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopMediaDownloads.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopMediaDownloads.kt

downloadMedia L18 · saveTubeVideo L80 · temp L85

### [DesktopMiniPlayer.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopMiniPlayer.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopMiniPlayer.kt

shouldShowDesktopMiniPlayer L56 · miniPlayerLocation L67 · DesktopMiniPlayerWindow L76 · DesktopMiniPlayerCard L141 · MiniWindowAction L277

### [DesktopPreferences.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopPreferences.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopPreferences.kt

DesktopPreferences L11 · updateAudioQuality L35 · updateVideoHeight L40 · updateHardwareDecoding L45 · updateMiniPlayerOnMinimize L50 · updateLyricsOffset L55 · updateDownloadFolder L60

### [DesktopSearchExplore.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSearchExplore.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSearchExplore.kt

DesktopDiscoveryCache L148 · getCover L154 · loadCover L156 · getMoodSections L165 · cachedMoodSections L172 · clear L175 · toDesktopSong L182 · hubIcon L193 · openPodcastCategoryRoute L200 · openExploreHub L208 · SpotifyCategoryTile L220 · SpotifyHashtagDiscoveryCard L319 · DesktopMoodCategoryTile L390 · DesktopFilterPill L418 · ResponsiveCardGridRows L456 · DesktopSearchScreen L484 · recordAndPlaySong L755 · recordSearchQuery L766 · DesktopMixedSearchRow L1476 · DesktopExploreScreen L1565 · DesktopPodcastsExploreScreen L1670 · DesktopPodcastRankingScreen L1905 · DesktopPodcastNewScreen L2021 · DesktopAudiobooksExploreScreen L2077 · songs L2104 · AudiobookPreviewDesktopCard L2290 · AudiobookRetryMessage L2342 · DesktopAudiobookCategoryScreen L2350 · DesktopLiveSessionsScreen L2541 · LiveConcertDesktopCard L2760 · LiveVenueDesktopCard L2799

### [DesktopSettings.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSettings.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSettings.kt

SettingsCategory L77 · normalizeSettingsQuery L87 · readDesktopPalette L92 · saveDesktopPalette L97 · DesktopSettings L113 · libraryGroup L155 · transfer L171 · choose L198 · savePlayback L208 · setDownloadFolder L216 · DesktopShortcutSettings L633 · save L637 · SettingsSection L708 · formatDesktopBytes L722 · SettingsToggle L727 · SettingsSlider L738 · EqualizerBandControl L756 · SettingsDivider L774 · SettingsRow L779 · SettingsRow L804 · DownloadPath L836 · SettingsChoice L850 · PaletteOption L884 · PalettePreview L905

### [DesktopShortcuts.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopShortcuts.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopShortcuts.kt

DesktopKeyChord L16 · encode L41 · decode L44 · desktopChord L53 · DesktopShortcut L60 · DesktopShortcutBindings L77 · chord L80 · actionFor L93 · assign L98 · restoreDefaults L107 · reload L115 · key L117

### [DesktopSliders.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSliders.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSliders.kt

sliderFraction L38 · sliderValueFromOffset L43 · SlimSlider L58 · updateFromX L116

### [DesktopSponsorBlock.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSponsorBlock.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSponsorBlock.kt

DesktopSponsorBlock L11 · updateEnabled L23 · updateCategory L28 · selectedSegments L34 · segments L40

### [DesktopSystem.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSystem.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopSystem.kt

recordDesktopDiagnostic L17 · desktopStartupLauncher L31 · isDesktopStartupEnabled L40 · setDesktopStartup L44 · runStartupRegistry L61

### [DesktopTubeFeed.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopTubeFeed.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopTubeFeed.kt

discoveryQueries L23 · tubeFeed L38 · mixedShorts L68 · interleaveShortsByChannel L121 · mixedHome L156 · feedSource L175 · feedSourceSuspend L185 · channelVideos L195 · kioskOrSearch L199

### [DesktopWindowChrome.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopWindowChrome.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/DesktopWindowChrome.kt

DesktopWindowGeometrySnapshot L77 · WinDwmapi L85 · DwmSetWindowAttribute L86 · WinNativeRect L90 · WinNativeMonitorInfo L98 · WinUser32 L105 · MonitorFromWindow L106 · GetMonitorInfoW L107 · SetWindowPos L108 · InvalidateRect L117 · WindowsBorderlessDwm L120 · resolveHwnd L144 · apply L156 · snapToMonitorPhysicalBounds L173 · invalidateHwnd L200 · invalidateNativeVideoHwnd L209 · clearSwingBordersAndBackground L213 · configureUndecoratedDesktopWindow L225 · currentWindowMonitorBounds L251 · revalidateContainerTree L275 · revalidateDesktopWindow L293 · clearAwtExclusiveFullscreenIfNeeded L307 · enterBorderlessFullscreen L317 · exitBorderlessFullscreen L338 · SyncUndecoratedWindowChromeEffect L395 · windowOpened L410 · windowActivated L411 · DesktopWindowFrame L425 · DesktopTitleBarRow L461 · WindowControlButton L542

### [Main.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/Main.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/Main.kt

FileSessionStorage L319 · load L326 · getString L353 · putString L356 · remove L362 · save L367 · Song L402 · asDesktopSong L426 · asTubeVideo L434 · asSearchResult L441 · Loop L445 · PlaySource L448 · toSong L454 · toSong L462 · toSong L464 · parseDurationTextSec L470 · toSong L488 · PendingSearch L507 · GlobalSearchState L510 · Access L515 · CardUi L517 · SectionUi L527 · toUi L529 · Route L535 · Album L536 · Artist L544 · MoodsHome L545 · Mood L546 · Chart L547 · History L548 · MyPlaylist L549 · Downloads L550 · Section L552 · Podcast L554 · PodcastsExplore L560 · PodcastRanking L561 · PodcastNew L562 · PodcastCategory L563 · AudiobooksExplore L564 · AudiobookCategory L565 · LiveSessions L566 · LaterEpisodes L567 · YtLikedSongs L569 · LaterEpisodeItem L574 · toSong L585 · LaterEpisodesStore L600 · ensureLoaded L606 · persist L636 · flow L660 · toggle L665 · remove L679 · clearAll L686 · LatestPodcastEpisodeItem L695 · PodcastsController L702 · isFollowing L759 · toggleFollow L761 · updateThumbnail L779 · registerEpisodes L789 · progressOf L799 · markFinished L801 · isLater L810 · toggleLater L812 · removeLater L830 · clearAllLater L834 · refreshLatestEpisodes L838 · renamePlaylistInStore L887 · movePlaylistInStore L898 · saveSongsAsNewPlaylist L907 · main L929 · setTubeFullscreen L995 · dismissMini L1081 · handleShortcut L1085 · FavoritesController L1279 · isFav L1304 · toggle L1306 · importAll L1317 · toggleOf L1332 · Notice L1337 · DownloadsController L1342 · isDownloaded L1373 · isDownloading L1375 · localPathOf L1378 · clearNotice L1381 · updatePending L1386 · download L1390 · fetch L1415 · remove L1461 · removeAll L1470 · sanitizeAccountsHost L1489 · AccountController L1504 · syncSessionDiagnostics L1573 · refresh L1582 · clearMessages L1597 · showInputError L1602 · login L1607 · updateAccountsOrPhoto L1651 · tryFetchPhoto L1700 · syncTube L1731 · synchronize L1751 · logout L1775 · AccountAvatar L1798 · AccountSettingsContent L1813 · AccountDialog L1834 · connect L1843 · openInBrowser L1848 · importCookies L1856 · chooseCookiesFile L2123 · PlayerController L2140 · audioCommand L2145 · lyricsOffsetMs L2153 · saveLyricsOffset L2156 · applyAudioFilters L2176 · setEqualizerBand L2188 · selectEqualizer L2203 · setSleepTimer L2274 · setSpeed L2293 · seekBy L2299 · monitorPlayback L2310 · saveCurrentEpisodeProgress L2357 · playQueue L2396 · playPodcastEpisode L2409 · playWithRelated L2424 · resolveFavorite L2445 · startCurrent L2482 · onStreamError L2569 · clearSongActionNotice L2600 · startSmartMix L2604 · generateMix L2663 · copySongLink L2688 · videoResumePosition L2697 · resumeFromVideo L2706 · restartAtPosition L2720 · pauseForVideo L2751 · togglePlay L2757 · next L2768 · previous L2798 · jumpTo L2817 · moveQueueItem L2828 · movedIndex L2830 · removeQueueItem L2842 · clearQueue L2865 · toggleShuffle L2887 · cycleLoop L2891 · toggleMute L2899 · enqueue L2905 · playNext L2909 · seekTo L2921 · setVolumeLevel L2927 · restoreQueue L2932 · saveQueue L2970 · release L2995 · desktopImageCacheBytes L3018 · trimImageCache L3020 · updateDesktopImageCacheLimit L3029 · rememberRemoteImage L3035 · RemoteImage L3046 · PlaybackArtwork L3066 · rememberPlaybackArtwork L3069 · PlaybackCover L3083 · clearDesktopCache L3133 · loadImage L3140 · dominantColor L3160 · rememberCoverTint L3186 · clock L3199 · NuvoxTheme L3202 · Loader L3256 · fmt L3275 · BackBar L3281 · MediaCard L3292 · SongRow L3377 · SongOptionsMenu L3478 · SongMenuItem L3574 · SongList L3593 · togglePartyWindowPlacement L3614 · resolveDesktopWindowPlacement L3617 · bottomScrollFade L3630 · PartyAmbientColors L3659 · rememberPartyAmbientColors L3662 · PartyScreen L3687 · PartySidePanel L3764 · PartyPanelTab L3837 · PartyNowPlaying L3873 · PartyControls L3978 · PlaybackProgress L4030 · PlayButton L4055 · App L4069 · navigate L4103 · traverse L4110 · songCountLabel L4412 · PlaylistsPanel L4415 · DeleteLocalPlaylistDialog L4650 · YtLikedSongsScreen L4686 · PlaylistPanelRow L4773 · PanelItem L4841 · NameDialog L4887 · AddToPlaylistDialog L4917 · save L4928 · MyPlaylistScreen L5021 · QueuePanel L5089 · LyricsPanel L5226 · desktopLyricsFont L5348 · DesktopLyricsOffsetControl L5355 · SyncedLyrics L5374 · DesktopTopBar L5423 · TopBarAction L5497 · DesktopContextPanel L5504 · DetailHost L5532 · openCard L5565 · cardSongOrNull L5588 · GlobalSearchBar L5603 · SearchSuggestions L5721 · SuggestionRow L5746 · NoticeBar L5761 · HomeScreen L5794 · HomeChips L5982 · PodcastsHomeTab L6003 · runPodcastSearch L6015 · coroutineScopeFallbackIdeas L6264 · PodcastResultCard L6281 · PodcastEpisodeCard L6315 · PodcastChannelScreen L6506 · PodcastCategoryScreen L6639 · LaterEpisodesScreen L6664 · pickMadeForYou L6735 · surprise L6744 · MadeForYou L6781 · move L6791 · SurpriseCard L6824 · QuickAccessRow L6851 · RecentlyPlayed L6876 · HistoryScreen L6923 · SectionsView L6957 · SectionRow L6971 · move L6980 · FeedCard L7014 · SmartMusicLibrary L7042 · LibraryScreen L7077 · AlbumScreen L7169 · ArtistScreen L7263 · AlbumsRow L7333 · DownloadsScreen L7346 · SectionScreen L7415 · ChartScreen L7434 · MoodsHomeScreen L7452 · MoodCategoryCard L7475 · MoodPlaylistsScreen L7480 · formatSpeedPill L7549 · PlayerBar L7553 · PlayerIcon L7746 · PlayerProgressLine L7751

### [MpvPlayer.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/MpvPlayer.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/MpvPlayer.kt

MpvApi L19 · mpv_create L20 · mpv_initialize L21 · mpv_set_option_string L22 · mpv_command L23 · mpv_command_async L24 · mpv_abort_async_command L25 · mpv_get_property L26 · mpv_set_property L27 · mpv_wait_event L28 · mpv_error_string L29 · mpv_terminate_destroy L30 · MpvNativeEvent L34 · MpvPlayer L41 · Event L47 · Status L49 · PlaybackPoll L59 · load L118 · pollPlayback L141 · pollEvent L185 · completeLoad L218 · positionMs L224 · videoHeight L226 · durationMs L232 · seek L234 · isPaused L236 · isBuffering L238 · setPaused L240 · setMute L242 · setVolume L244 · setSpeed L246 · disableSubtitles L248 · addSubtitles L250 · setEqualizer L252 · stop L255 · close L265 · option L271 · tryOption L273 · command L276 · commandAsync L279 · getDouble L282 · getFlag L286 · setDouble L290 · setFlag L297 · checkResult L304

### [SessionCookieParser.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/SessionCookieParser.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/SessionCookieParser.kt

ParsedSessionCookies L6 · SessionCookieParser L13 · ScopedCookie L21 · parse L29 · hasSession L52 · unscopedHeader L55 · curlCookies L68 · scopedCookies L88 · scopedHeader L119 · parsePair L127

### [SessionCrypto.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/SessionCrypto.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/SessionCrypto.kt

SessionCrypto L17 · isSupported L30 · protect L33 · unprotect L39 · hasSessionMagic L46

### [TubeDesktop.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/TubeDesktop.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/TubeDesktop.kt

TubeVideoRequest L55 · TubeMiniPlayback L61 · DesktopTubeState L68 · download L83 · delete L102 · editHistory L117 · editLibrary L129 · TubeDesktop L143 · navigate L212 · openChannel L218 · play L229 · listen L251 · leaveVideo L260 · like L283 · watchLater L286 · enqueue L289 · copy L295 · TubeHeading L680 · TubeChips L686 · TubeChannelShelf L704 · TubeSidebar L726 · TubeNotice L794 · shortsGridColumns L803 · TubeShortCard L807 · ShortsBadge L911 · TubeCard L926 · TubeQuickAction L990 · WatchAction L1004 · TubeSideTab L1012 · filterRelatedVideos L1019 · shouldCollapseDescription L1043 · nextTheaterMode L1046 · TubeWatchLayout L1050 · TubeCommentsState L1149 · toggleReplies L1165 · rememberTubeCommentsState L1192 · TubeWatchInfoSection L1224 · TubePillAction L1361 · TubeDescriptionCard L1392 · TubeCommentsSection L1436 · TubeCommentItem L1517 · TubeWatchSidePanel L1619 · TubeSideItem L1795

### [TubePlayerWindow.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/TubePlayerWindow.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/TubePlayerWindow.kt

PreparedTubeMedia L58 · TubeLoadPhase L64 · TubePlayback L66 · isTubeLivePlayback L87 · shouldSeekTubePlayback L93 · tubeDisplayedProgress L99 · ShortStageBounds L108 · calculateShortStageBounds L110 · createTubeVideoCanvas L122 · isOpaque L127 · update L129 · paint L133 · applyDarkSwingHost L139 · createTubeVideoHostPanel L148 · addNotify L155 · reshape L162 · doLayout L167 · syncCanvasBounds L172 · syncTubeVideoSurface L181 · TubePlaybackView L226 · controlPlayer L286 · seek L291 · togglePlay L300 · toggleMute L312 · toggleFull L318 · ancestorMoved L383 · ancestorResized L384 · componentResized L387 · componentMoved L388 · componentShown L389 · loadCurrentCandidate L515 · TubeVideoLayout L953 · ShortNavButton L974 · TubeIcon L1009 · TubeChoices L1026 · TubeLiveBadge L1033 · tubeTime L1064

### [TubeVideoQuality.kt](../desktop/src/main/kotlin/com/marco/nuvox/desktop/TubeVideoQuality.kt)

desktop/src/main/kotlin/com/marco/nuvox/desktop/TubeVideoQuality.kt

preferredVideoCandidates L5 · codecPriority L18

### [AndroidSessionStorage.kt](../android-shared/src/main/kotlin/com/marco/nuvox/data/AndroidSessionStorage.kt)

android-shared/src/main/kotlin/com/marco/nuvox/data/AndroidSessionStorage.kt

AndroidSessionStorage L6 · getString L10 · putString L20 · remove L31

### [AppSecurity.kt](../android-shared/src/main/kotlin/com/marco/nuvox/data/AppSecurity.kt)

android-shared/src/main/kotlin/com/marco/nuvox/data/AppSecurity.kt

AppSecurity L17 · getOrCreateSecretKey L35 · isEncrypted L58 · encrypt L60 · encryptPlaintext L66 · decrypt L78 · sanitizeLogMessage L97

### [NuvoxAboutContent.kt](../android-shared/src/main/kotlin/com/marco/nuvox/ui/NuvoxAboutContent.kt)

android-shared/src/main/kotlin/com/marco/nuvox/ui/NuvoxAboutContent.kt

NuvoxAboutContent L26

### [AppUpdateNotice.kt](../shared-ui/src/main/kotlin/com/marco/nuvox/ui/AppUpdateNotice.kt)

shared-ui/src/main/kotlin/com/marco/nuvox/ui/AppUpdateNotice.kt

StartupUpdateNotice L33 · CheckForUpdates L58 · UpdateNoticeDialog L105

### [PlaylistImportDialog.kt](../shared-ui/src/main/kotlin/com/marco/nuvox/ui/PlaylistImportDialog.kt)

shared-ui/src/main/kotlin/com/marco/nuvox/ui/PlaylistImportDialog.kt

PlaylistPreview L32 · PlaylistImportDialog L40
