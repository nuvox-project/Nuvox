# 03 · Auditoría multimedia

Los localizadores corresponden al árbol en disco y se completan con las rutas y símbolos de 01. Las capacidades configuradas requieren prueba en equipos reales.

## Audio y video

|Función|Archivo y líneas|Lectura técnica|
|---|---|---|
|Música y segundo plano|app PlaybackService.kt 98–145,275–316,350–377. AndroidManifest.xml 119–127|MediaSessionService construye ExoPlayer con DefaultMediaSourceFactory y SmartAudioCacheDataSource. El activo gestiona foco y desconexión ruidosa. El auxiliar espera sin foco|
|Transición|PlaybackService.kt 62–65,466,581–631,714–718. PlaybackLevels.kt 29–39|Precarga gapless de referencia 2 s cuando no hay fundido. Solape con dos motores, transferencia de foco y curvas seno/coseno. Directos, repetición de pista y duraciones fuera de [30 s,600 s) excluidos del solape. Tope 12 s y un tercio de pista|
|Efectos y rutas|Equalizercontroller.kt 104–212,296–348. Headphonesresume.kt 20–21|attach intenta DynamicsProcessing, alternativa Equalizer clásico y LoudnessEnhancer. BassBoost y Virtualizer sujetos a soporte. USB_HEADSET y Bluetooth A2DP figuran en detección. Ver 04|
|Video compartido|YTMusicApi.kt 1885–1975,2012–2092|NewPipe y alternativa, fuentes progresivas, separadas y manifiestos HLS/DASH de directo. El consumidor decide cómo abrirlos|
|Tube|TubePlayerController.kt 110,190–193,227–269,564–592,675–696,1054,1091–1092. TubeStreamChoice.kt 7–22|ExoPlayer. 720p inicial, opciones 360/480/720/1080. Prefiere pistas combinadas sobre 360 si disponibles, MergingMediaSource para audio separado, progresivo de respaldo y solo audio. Calidad solicitada puede diferir de la cargada|
|Buffer y fallos|PlaybackService.kt 241–278,352. TubePlayerController.kt 110,193,227,612,922–930|Música min/max/inicio/reinicio 15/30/1/1,5 s. Tube streaming 20/60/1,5/3 s. Vigilancia de arranque musical, reintento Tube y caché de fuentes. Son parámetros, no tiempos medidos|
|Shorts y ventanas|TubePlayerController.kt 327–364. TubeShortsFeedGenerator.kt 61–100. Tube MainActivity.kt 383–391,1248–1285,2239. TubePlaybackService.kt 9 y manifiesto 91–93|playShort, precarga cancelable, control de vistos. Mini integrado y pantalla completa con gestión de barras y vuelta. Servicio de reproducción. Sin confirmar teatro Android ni PiP del sistema|
|Desktop Tube|TubeVideoQuality.kt 5–23. TubePlayerWindow.kt 69,240–254,330,402,455–458,883–889. MpvPlayer.kt 92–98,211|Ordena por altura y a igualdad AVC, VP9, otros, AV1. Si faltan candidatos dentro del límite puede probar alturas superiores. hwdec auto-safe o deshabilitado, audio-add separado, tecla T para teatro y estado de pantalla completa|
|Decodificación|app/build.gradle.kts 148–153, app-tube/build.gradle.kts 125–131, MpvPlayer.kt 19–107|Android delega a Media3 y decodificadores disponibles. No se identificó selección obligatoria de hardware. Solo Tube declara explícitamente extensiones HLS y DASH. Verificar directos en música. Windows delega a libmpv. Ninguna prioridad equivale a soporte de perfil o aceleración efectiva|

## Biblioteca

|Función|Evidencia y mecanismo|
|---|---|
|Archivos y arte|LibraryScreen.kt 3664,3841–3862 consulta MediaStore y arma URI por ID. LocalAudioArtwork.kt 28–62,100 resuelve arte y extrae embeddedPicture. Coil para presentación. PlaybackService.kt 392–409 consume metadatos de pista. AudioContainerInspector.kt 80–108 reconoce indicios ID3/MPEG. Sin editor ID3 general acreditado|
|Listas, favoritos e historial|PlaylistsStore.kt 21–54 crea, renombra y mueve. FavoritesStore.kt 45–75 alterna favoritos. RecentsStore.kt 29–76 separa perfiles. PlayStatsStore.kt 45–105 persiste reproducciones y ordena destacados. TubeLibrary.kt 30–54 gestiona suscripciones. TubeAccountStore.kt 22–61 selecciona perfil|
|Búsqueda y libros|SearchScreen.kt 96–140 contiene filtros y caché mixta. YTMusicApi.kt 643,659,735,1050–1148 busca canciones, videos de audiolibros y listas, con Flow de resultados. No se acreditó lector de capítulos de libros locales|
|Podcasts|Podcastdiscovery.kt 35–112 consulta y analiza JSON. Podcastsstore.kt 25–76 sigue canales. Episodeprogressstore.kt 59–147 registra episodios y guarda progreso. LibraryScreen.kt 564 recupera portada|
|Personalización|Similarsongsengine.kt 17–51 define semilla, cola y consultas a getRelatedSongs, YTMusicApi.kt 3322. SmartPlaylistsProvider.kt 15–58 usa actividad reciente y frecuentes. TubeRecommendations.kt 4–19 ordena inicio. GoogleSongSearchButton.kt 25,71 abre actividad externa. Sin huella acústica propia demostrada|

## Infraestructura

```mermaid
flowchart LR
 R[Resolución de pista] --> S[Streaming y caché]
 R --> W[Worker]
 W --> B[Archivo temporal]
 B --> I[Inspección]
 I -->|aceptado| L[Almacenamiento local]
 I -->|rechazado| R
```

|Área|Trazabilidad|
|---|---|
|Descargas de música|MusicDownloadWorker.kt 17–49,80–82,159 usa OkHttp, resolución por intento y validación del temporal. MusicFileDownloader.kt 29–30,97,156–187,225 descarga con rangos de 512 KiB, límite de concurrencia 6 y escritura aleatoria o secuencial. DownloadActions.kt 161,223 usa MediaStore|
|Descargas Tube|TubeDownloadWorker.kt 67–76,109–116,153–161,204,244,286–303 comparte descargador e inspector. Declara límite 1 GiB y dos reintentos. combinarPistas usa MediaMuxer MP4. Multiplexar conserva muestras codificadas en esa etapa. TubeDownloadFile.kt 88,142 publica audio|
|Desktop|DesktopMediaDownloads.kt 18,80–85 separa downloadMedia y saveTubeVideo con temporales. Main.kt 1373–1390 expone estado y acción. No asumir validación idéntica a Android|
|Caché y persistencia|AudioDiskCache.kt 37–86,122–144,170–199 usa LRU, clave por ID/calidad, SimpleCache y StandaloneDatabaseProvider. Revisa parciales por itag. SmartAudioCacheDataSource.kt 71,245–263 maneja HTTP parcial y fábricas de caché. NuvoxDataStores.kt 25–53 resuelve directorio de preferencias. Sin esquema Room central identificado|
|Concurrencia y red|YTMusicApi.kt 643,1050,1521 separa I/O y flujos. ChunkedHttpDataSource.kt 21–90 abre y cierra tramos. TubePlayerController.kt 342–364,922 sincroniza acceso y cancela precarga. Newreleasesworker.kt 12–57 consulta novedades. Manifiestos app 135 y Tube 100 declaran dataSync. Connect se detalla en 02|

Las pruebas existentes son referencias de diseño. No se ejecutaron. Falta verificar interrupción por el sistema, reasignación de sesión y cambios de cuenta durante descargas.