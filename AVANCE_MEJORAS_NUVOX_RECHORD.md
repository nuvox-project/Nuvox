# Nuvox · Registro de Avance y Hoja de Ruta (Mejoras inspiradas en ReChord)

**Última actualización:** 15 de diciembre de 2026  
**Commit base en `main`:** `17c995c` (*Separar las publicaciones de Android, Tube y Desktop y mantener el manifiesto de actualizaciones*)  
**Dispositivo físico verificado por ADB:** Samsung `SM-S711B` (Android 15, `R58N821VBQL`)  
**Reglas obligatorias:** Leer `AGENTS.md` primero. Respetar archivos restringidos, usar JDK 17 (`Temurin 17`) y guardar siempre en UTF-8 sin BOM.

---

## 1. Cambios previos del usuario conservados intactos (sin commitear aún)

Estos archivos ya tenían ediciones locales previas a estas mejoras y fueron preservados sin pisar su lógica:
- `NUVOX_INICIO_CHAT_NUEVO.md`
- `app/src/main/java/com/marco/nuvox/ui/AddToPlaylistDialog.kt`
- `app/src/main/java/com/marco/nuvox/ui/PlayerScreen.kt` *(conservando `PlayerScrollSections` y `PlayerLyricsPeekCard`, conectándolos a la vista inmersiva estilo ReChord y al selector manual de letras)*
- `app/src/main/java/com/marco/nuvox/ui/Playlistdetailscreen.kt`
- `core/src/main/kotlin/com/marco/nuvox/data/YTMusicApi.kt` *(sección de búsqueda híbrida Canciones/Videos en líneas ~1087–1138 intacta)*
- `core/src/main/kotlin/com/marco/nuvox/player/Similarsongsengine.kt`

---

## 2. Bloques YA implementados, testeados e instalados en el teléfono

### ✅ Bloque A — Descargas rápidas, detección real de formato y visibilidad en memoria interna (`:core`, `:app`, `:app-tube`)
- **Selección dedicada para descargas (`YTMusicApi.getDownloadAudioUrl`)**: omite transmisiones en vivo (HLS/DASH), prioriza streams de solo audio `M4A` (`audio/mp4`) por compatibilidad universal y rota de candidato/cliente en reintentos.
- **Inspección de *magic bytes* (`AudioContainerInspector.kt` en `:core`)**: verifica la cabecera binaria real (`ftyp` M4A/MP4, `1A 45 DF A3` WebM, `OggS`, `ID3`/MPEG MP3, ADTS AAC) antes de mover el `.part`. Rechaza respuestas HTML, manifiestos de texto o archivos truncados, y publica el archivo con su extensión y `MIME_TYPE` verdaderos.
- **Descarga paralela anti-throttling (`MusicFileDownloader.kt` promovido a `:core`)**: usa 6 fragmentos HTTP `Range` de 512 KB en paralelo con `User-Agent` alineado al cliente del stream (`ANDROID_VR`, `IOS`, `ANDROID_CREATOR`, Web). En **Nuvox Tube** (`TubeDownloadWorker.kt`) además descarga video + audio 720p en simultáneo con porcentaje `%` en vivo en la notificación.
- **Publicación visible en `MediaStore` también en Nuvox Tube (`TubeDownloadFile.kt`, `TubeViewModel.kt`)**:
  - Nuvox Android publica en `Music/Nuvox/` y `Movies/Nuvox/`.
  - Nuvox Tube publica automáticamente en `Music/NuvoxTube/` (audios) y `Movies/NuvoxTube/` (videos visibles en *Mis Archivos* y *Galería*).
- **Tests**: `AudioContainerInspectorTest.kt`, `MusicFileDownloaderTest.kt`, `TubeDownloadFileTest.kt`.

### ✅ Bloque B — Control de memoria en sesiones largas y recuperación ante errores (`:core`, `:app`)
- **`SynchronizedCache` acotada (`Synchronizedcache.kt`)**: expulsión LRU y liberación automática de cada `Mutex` mediante conteo de corrutinas en espera (`activeLockCount == 0` en reposo) sin romper *single-flight*.
- **Recuperación de reproducción (`Playbackerrorrecoverypolicy.kt`, `YTMusicApi.kt`, `PlaybackQueue.kt`)**:
  - Tope en `rejectedAudioAttempts` y reseteo automático por `videoId` al alcanzar `Player.STATE_READY`.
  - `SkipBrokenItemPolicy` amplía el cambio de stream a timeouts, rangos inválidos y contenedores dañados, invalida la caché de disco antes de reintentar y **respeta `player.playWhenReady`**.
- **Tests**: `SynchronizedCacheTest.kt`, `SkipBrokenItemPolicyTest.kt`.

### ✅ Bloque C — Persistencia incremental de la cola y conservación de `isExplicit` (`:core`, `:app`)
- **`QueueStore.saveCursor` y `QueuePersistenceManager`**: separa el guardado liviano de cursor (`currentIndex`, `shuffleEnabled`, `repeatMode`) de la serialización completa del `JSONArray` y evita reconstruir todos los `SearchResult` en `onMediaItemTransition`.
- **Metadato `isExplicit`**: se preserva en `MediaMetadata.extras` (`PlaybackQueue.kt`) y en `QueueStore` con lectura retrocompatible.
- **Tests**: `QueuePersistenceTest.kt`.

### ✅ Bloque D — Caché inteligente de audio en disco con Media3 (`:app`)
- **`AudioDiskCache.kt` + `ConfigurableLruCacheEvictor`**: `SimpleCache` singleton por proceso en `cacheDir/audio_stream_cache`, registrada en `CacheTools` y con límite LRU ajustable en caliente (`Desactivada`, `128 MB`, `256 MB`, `512 MB` por defecto, `1 GB`, `2 GB`).
- **`SmartAudioCacheDataSource.kt` + `PlaybackChunkedHttpDataSource`**: arranque instantáneo desde flash (`0` red) en temas completados, validación de `itag` en tramos parciales, lectura HTTP por bloques `Range` de 1 MB y respeto de **Modo Incógnito**.
- **Tests**: `AudioDiskCacheTest.kt`.

### 🧪 Bloque E — Múltiples proveedores de letras + Vista inmersiva e interactiva estilo ReChord (INSTALADO PARA VALIDACIÓN FINAL) (`:core`, `:app`, `:desktop`, `README.md`)
- **Cuatro fuentes integradas (`LyricsProviders.kt` + `Lyricsrepository.kt`)**: **LRCLIB**, **SimpMusic Lyrics API**, **KuGou LRC** y **YouTube Music oficial** (InnerTube `next` → `browse`).
- **Correcciones aplicadas sobre los 4 puntos reportados en prueba real:**
  1. **Filtro anti-idioma cruzado (`LyricsLanguageGuard.kt`)**: bloquea letras homónimas en inglés/portugués cuando la pista es en español, descarta candidatos en alfabetos no latinos para temas latinos y sanea líneas bilingües CJK de KuGou conservando únicamente los versos en español/latín.
  2. **Mayor cobertura en canales hispanos y edits (`Lyricsrepository.kt`)**: `cleanArtist()` limpia sufijos de canal (`"Oficial"`, `"Official"`, `"Canal Oficial"`, `"Music"`, `"TV"`, `"Records"`) **antes** de armar la consulta FTS (`?q=`) de LRCLIB (donde antes `"Roze Oficial"` devolvía `0` resultados), y `cleanTitle()` elimina `(Prod. ...)` / `(Dir. ...)`. Además la letra ahora se precarga apenas empieza la canción sin esperar a desplegar la hoja inferior.
  3. **Interacción verso a verso y selector manual (`ImmersiveLyricsComponents.kt`)**:
     - En letras sincronizadas, tocar cualquier verso salta al instante (`onSeek`), con píldora de ajuste fino (`-0.5s / Sync / +0.5s`) y pausa inteligente de 4 s al scrollear manualmente (*"Sincronizar con la voz"*).
     - En letras planas (`PlainOnly`), los versos son individuales e interactivos (salto proporcional en la canción + banner directo *"Buscar LRC"*).
     - **Selector manual de candidatos (`LyricsCandidatePickerDialog`, botón *"Otra letra"*)**: consulta en paralelo LRCLIB, SimpMusic, KuGou y YouTube Music con buscador editable para elegir cualquier versión sincronizada y fijarla por `videoId` (`selectManualLyrics`).
  4. **Efecto visual animado estilo ReChord (`ReChordImmersiveLyricsOverlay`)**: fondo atmosférico con portada desenfocada + pulso radial del color dominante, desenfoque progresivo por distancia al verso activo (Android 12+), escala `spring` suave, barra viva de progreso vocal en el verso actual e interludios rítmicos animados (`• • •`).
- **Tests**: `LyricsRepositoryTest.kt` (incluyendo `LyricsLanguageGuard`, limpieza de canales `Oficial`/`Prod.` y `selectManualLyrics`).
- **Estado**: instalado en `SM-S711B`; pendiente confirmación final del usuario en uso real antes de darlo por cerrado definitivamente.

### ✅ Bloque F — Crossfade real superpuesto entre canciones con doble reproductor (`:core`, `:app`)
- **Curvas de potencia constante (`PlaybackLevels.kt`)**: `crossfadeOverlapMillis`, `equalPowerFadeOut` (`cos`) y `equalPowerFadeIn` (`sin`) manteniendo `cos² + sin² = 1` sin caída de volumen a mitad de la mezcla.
- **Coordinación de doble `ExoPlayer` (`PlaybackService.kt`, `PlaybackQueue.kt`, `Headphonesresume.kt`)**:
  - Creación perezosa del reproductor secundario solo cuando `crossfadeSeconds > 0`, compartiendo el mismo `audioSessionId` para que `Equalizer` y `BassBoost` procesen ambas pistas sin saltos.
  - Precarga silenciosa (`6 s` antes de la ventana de mezcla) copiando la cola completa y el `ShuffleOrder` exacto, con `handleAudioFocus = false` en el secundario para no cortar al principal.
  - Durante la ventana de superposición (`2 s` a `12 s`), el entrante sube con curva `sin` mientras el saliente baja con curva `cos` (`pauseAtEndOfMediaItems = true`), transfiriendo limpiamente `MediaSession`, `PlaybackQueue` y `HeadphonesResumeController`.
- **Tests**: `PlaybackLevelsTest.kt`.

### ✅ Bloque G — Ecualizador Avanzado de 10 bandas DSP + Preamp + Limitador + Espacial 3D (`:core`, `:app`)
- **Motor DSP (`EqualizerController`, `EqualizerCurve.kt`)**:
  - En Android 9+ (API 28+) utiliza `DynamicsProcessing` nativo sobre el `audioSessionId` compartido con **10 bandas ISO** (`31 Hz` a `16 kHz`, rango `±15 dB`), **Preamplificador** (`-12` a `+12 dB`) y **Limitador Anti-Clipping** (`threshold = -0.5 dB`, `ratio = 10:1`).
  - Fallback transparente a `Equalizer` clásico + `LoudnessEnhancer` en API 24–27 con remuestreo logarítmico automático entre 10 y 5 bandas.
  - Integra `BassBoost` (*Sub-Graves*) y `Virtualizer` (*Espacial 3D*), con escucha en tiempo real mientras se arrastran los deslizadores (`EqualizerInfoHolder.previewLive`).
- **Interfaz y perfiles (`EqualizerSettingsSection`, `Equalizersettings.kt`)**:
  - Gráfico interactivo con curva Bézier en vivo sobre eje `0 dB`, botón de *Auto ganancia* (*headroom* automático), botón *Plano (0 dB)*, 10 presets curados (incluyendo *Graves Profundos*, *Urbano / RKT*, *Voces / Podcast*, *Claridad HD*, *Nocturno Suave*) y guardado/eliminación de **perfiles personalizados del usuario**.
- **Tests**: `EqualizerCurveTest.kt`.

---

## 3. Próximos pasos pendientes en orden

1. **Validar en el teléfono la nueva experiencia completa de Letras v3** *(probar cobertura en canales "Oficial" y Turreo Edits, filtro de idioma, vista inmersiva estilo ReChord y botón "Otra letra")*.
2. **Revisión y commit limpio en Git** *(verificando `git status -s` y `git diff` sin tocar archivos restringidos)*.
3. **Pedidos de la comunidad (Facebook, 15/12/2026) — evaluar e implementar:**
   - **Modo karaoke / eliminar voz** (pedido por Ramón): filtro de cancelación de voz central (resta L−R o DSP sobre el `audioSessionId` compartido), combinable con la vista de letras inmersiva.
   - **Editar información de la canción manual o automáticamente** (pedido por Sanchez Kevin): título, álbum, artistas, colaboradores, año, con autocompletado desde YouTube Music/MusicBrainz y guardado local (y etiquetas en archivos descargados).
   - **Control de velocidad de reproducción** (pedido por Cesar Chavez): selector de velocidad (ej. 0.5x a 2x) con `PlaybackParameters` de Media3, revisando compatibilidad con crossfade.
4. **Etapa futura (🟢):** Escucha sincronizada (*Listen Together* / completar *Nuvox Connect*) y salida Audio Hi-Res / USB DAC.

---

## 4. Cómo retomar rápido en un chat nuevo

Pegar o indicar al asistente:
> *"Leé `AGENTS.md` y `AVANCE_MEJORAS_NUVOX_RECHORD.md` para retomar desde el punto 3.1 (validar Letras v3 o avanzar con revisión/commit y etapa futura)."*
