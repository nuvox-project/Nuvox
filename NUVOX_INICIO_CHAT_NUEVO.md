# Nuvox: guía para continuar en un chat nuevo

## Contexto del proyecto

- Repositorio: `C:\Users\marco\Desktop\Proyecto_Android`
- Informe anterior adjunto: `C:\Users\marco\Downloads\output.md`
- Leer primero `AGENTS.md` y seguir las restricciones de `PROMPT 00`.
- No inspeccionar `SongClassifier.kt`, keystores, credenciales, sesiones, cookies ni archivos `.env`.
- No realizar operaciones Git remotas.

## Estado de la auditoría

- `output.md` contiene la revisión arquitectónica inicial y los informes de las fases 01–03.
- En la conversación anterior estaban disponibles las fases 08–14.
- Los informes completos de las fases 04–07 no estaban disponibles. No inventar sus resultados; recuperarlos si se necesitan para completar la auditoría.
- La FASE 15 fue exclusivamente de diagnóstico. No se modificó código ni se generaron archivos durante esa auditoría.
- La segunda revisión no confirmó ningún P0. Algunos P0 originales fueron falsos positivos o se degradaron a riesgos condicionados.
- El MSI no se pudo inspeccionar: no había un artefacto accesible para revisar sus metadatos y estructura.

## Hallazgos prioritarios depurados

La revalidación del checkout actual encontró estos cambios respecto del informe anterior:

1. **Android — descarga de video: ya conectada al flujo correcto.** `LibraryScreen` llama a `rememberVideoDownloader`; este programa `VideoDownloadWorker`, que usa `downloadVideoFile` y guarda un elemento marcado como video. El hallazgo de descarga MP4 como audio está obsoleto para el código actual.
2. **Android — reintentos de audio: ya limitados.** `MusicDownloadWorker` declara `MAX_RETRY_COUNT = 2` y termina con fallo después de tres intentos totales. El hallazgo anterior está obsoleto para el código actual.
3. **Android — cookies al recrear login: ya se preservan durante cambios de configuración.** `LoginScreen` no cancela el alta pendiente ni limpia las cookies cuando la actividad cambia de configuración; limpia cookies al cancelar fuera de ese caso y después del login exitoso. El hallazgo anterior está obsoleto para el código actual.
4. **Android — riesgos P2 de reproducción previos: no reproducidos en el código actual.** `NuvoxApp` inicializa preferencias, NewPipe, sesión y cola antes de Activity/Worker; la UI espera la restauración; el controlador trata errores del futuro y libera el recurso; la cola usa claves estables para filas repetidas. Los hallazgos correspondientes del informe previo están obsoletos en este checkout.
5. **Nuvox Tube — tráfico HTTP permitido, riesgo potencial confirmado en el consumidor.** El manifiesto declara `usesCleartextTraffic=true`. No hay URL HTTP externa fija en las fuentes de producción revisadas; sin embargo, los streams dinámicos del extractor llegan a OkHttp/Media3 sin validación HTTPS en todos los flujos y se permiten redirecciones entre protocolos. No se confirmó que el extractor devuelva HTTP ni que se envíen credenciales por esa ruta.
6. **Nuvox Tube — biblioteca sincronizada compartida, comportamiento confirmado y diseño posiblemente intencional.** Los datos de cuenta se fusionan en preferencias comunes; el comentario de `TubeLibrary` y una prueba existente respaldan el modelo de biblioteca compartida. Solo es defecto si el requisito es aislarla por cuenta.
7. **Core — sync parcial: el hallazgo previo está corregido en el checkout actual.** `TubeAccountSyncResult` distingue listas nulas por fallo de listas vacías válidas, y la UI muestra `syncError` y actualiza solo secciones obtenidas.
8. **Core — sobrescritura de datos inválidos: las rutas revisadas están protegidas.** Favoritos, playlists y álbumes usan `libraryListOrNull` y cancelan la mutación si el JSON no se puede leer. Sus flujos de lectura aún pueden mostrar lista vacía; eso no demuestra sobrescritura.
9. **Android Shared — fallo de cifrado: el hallazgo previo está corregido.** `putString` omite la escritura y conserva la clave previa si el cifrado devuelve `null`.
10. **Desktop/MSI — evidencia insuficiente.** Falta el informe completo de fase 05 y no se revisó un MSI generado. No asumir compatibilidad ni defectos del instalador sin esa evidencia.

## Revalidación adicional del HEAD actual

HEAD revisado: `84862a1`.

`output.md` contiene referencias a la fase 04 dentro de listas de alcance pendiente, no un informe de resultados de esa fase. No se encontraron informes completos de las fases 04–07 en el adjunto ni entre los Markdown del repositorio.

Hallazgos del informe antiguo de prioridad alta que siguen visibles en el código y necesitan una revisión/decisión antes de repararse:

- **Cancelación de extracción multimedia:** `OkHttpDownloaderImpl.cancellableExtraction` cancela la llamada NewPipe activa, pero algunos fallbacks de `YTMusicApi` usan `HttpURLConnection` síncrono y no observan esa cancelación. El catch genérico alrededor de la extracción puede activar esos fallbacks después de cancelar. Impacto condicionado a cancelar durante la extracción.
- **Payload JSON armado manualmente:** `runSearchShelf`, `searchPlaylists` y `findArtistBrowseId` solo escapan comillas. Barras inversas y caracteres de control pueden producir JSON inválido. Condicionado a búsquedas/textos con esos caracteres.
- **Rechazos de audio acumulativos:** `rejectedAudioAttempts` se incrementa por `reportAudioUrlRejected` y no se ve un reset; puede mantener selecciones de stream degradadas durante la vida del proceso. La severidad y política de expiración requieren definir el comportamiento esperado.
- **I/O síncrono de progreso de podcasts:** `EpisodeProgressStore.ensureLoaded` carga todas las entradas dentro de un lock y sus funciones son síncronas; pantallas llaman `progressFlow` desde UI. Es una oportunidad/riesgo de jank, sin medición de impacto.
- **Restauración de cola corrupta:** `QueueStore.restore` captura JSON de array inválido, pero un solo objeto incompleto durante el recorrido puede abortar la restauración completa. Requiere un elemento persistido malformado.
- **Nuvox Connect:** el manifiesto Android revisado no declara `ACCESS_LOCAL_NETWORK`, aunque el diálogo comprueba ese permiso en runtime. Impacto condicionado a las versiones de plataforma que lo requieran; verificar política/API antes de cambiar manifiesto.
- **Sincronización de cuentas:** `YouTubeAccountApi` ya distingue solicitudes fallidas de listas vacías y las capas muestran `syncError`; sin embargo, sus llamadas OkHttp usan `execute()` bloqueante y la selección `X-Goog-AuthUser` sigue fija en `0`. Revisar cancelación y cuentas de marca; no confundirlo con el hallazgo anterior de “siempre devuelve éxito”.
- **Tube y cleartext:** el manifiesto permite HTTP; los URLs de streams dinámicos llegan a consumidores sin validación HTTPS uniforme y el reproductor permite redirecciones entre protocolos. No está confirmado que se obtengan streams HTTP.

Correcciones ya presentes en el checkout, que no deben volver a implementarse a partir del informe antiguo: inicialización `NuvoxApp`, future del `MediaController`, espera/restauración de cola, claves estables de filas, límite de reintentos, acción de descarga MP4, guardado de cookies durante cambios de configuración, manejo de fallo de cifrado, resultados parciales de sync y guardas contra sobrescritura de JSON ilegible en favoritos/playlists/álbumes.

## Orden recomendado de trabajo

1. Verificar si los URLs dinámicos de streams y sus redirecciones pueden ser HTTP; no desactivar cleartext de forma global basándose solo en URLs fijas.
2. Confirmar/documentar que la biblioteca de Tube es compartida entre cuentas; no particionarla sin un requisito explícito.
3. Recuperar fases 04–07 y revalidar los demás hallazgos contra el `HEAD` actual antes de reparar.
4. Revisar el empaquetado MSI cuando haya un artefacto accesible.
5. Abordar después oportunidades de rendimiento, deuda técnica y pruebas de regresión.

## Prompt para iniciar el siguiente chat

```text
Continúa el trabajo de auditoría y reparación de Nuvox en:

C:\Users\marco\Desktop\Proyecto_Android

Antes de actuar, lee AGENTS.md y respeta PROMPT 00. No inspecciones
SongClassifier.kt ni archivos de credenciales, sesiones, cookies,
keystores o .env. No hagas operaciones Git remotas.

Informes disponibles:
- output.md contiene la revisión inicial y las fases 01–03.
- En el chat anterior estaban disponibles las fases 08–14.
- Los informes completos de las fases 04–07 no estaban disponibles.
  No inventes sus resultados.

Hallazgos prioritarios depurados:
1. El checkout actual ya conecta la acción MP4 con VideoDownloadWorker y
   limita los reintentos de MusicDownloadWorker a tres intentos totales.
   No reimplementar esos dos puntos sin evidencia de regresión.
2. LoginScreen ya preserva cookies durante cambios de configuración.
   No revertir este comportamiento.
3. Android: los riesgos de inicialización, restauración de PlaybackQueue,
   conexión de MediaController y claves de filas citados antes no se
   reproducen en el código actual inspeccionado.
4. Tube: el manifiesto permite cleartext; los consumidores usan URLs de
   medios dinámicas y no validan HTTPS uniformemente. La presencia de
   streams/redirecciones HTTP no está confirmada.
5. Tube: la biblioteca compartida entre cuentas concuerda con comentario
   y prueba existentes; confirmar/documentar el requisito del producto.
6. Core: syncAll ya diferencia fallos y listas vacías; las rutas de
   mutación de favoritos, playlists y álbumes ya preservan JSON ilegible.
7. Android Shared: putString ya conserva el valor anterior si falla el
   cifrado.
8. Desktop/MSI: evidencia insuficiente; falta el informe completo de
   fase 05 y no se pudo revisar un MSI generado.

Antes de modificar código, comprueba el estado actual del checkout y
vuelve a trazar el flujo completo del hallazgo elegido. Los informes
anteriores pueden estar desactualizados.

Empieza recuperando las fases 04–07 y revalidando los hallazgos contra el
HEAD actual. Para Tube, primero determina estáticamente dónde se
consumen los URLs dinámicos y qué validaciones de esquema se aplican;
confirma el requisito de biblioteca compartida antes de proponer cambios.
Si confirmas un
defecto actual, implementa solo la corrección mínima de ese hallazgo y
enumera los archivos modificados. No amplíes el alcance. No ejecutes
pruebas, compilaciones ni la aplicación salvo que te lo pida.
```

## Pendientes para el trabajo posterior

- Recuperar los informes completos de las fases 04–07.
- Recuperar los informes completos de las fases 04–07.
- Verificar el esquema de URLs dinámicos y redirecciones en los flujos de Tube.
- Confirmar/documentar el modelo compartido de la biblioteca de Tube.
- Revalidar los otros informes contra el estado actual del repositorio.
- Cuando exista un MSI, inspeccionar únicamente sus metadatos y estructura, respetando las restricciones originales.
- Validar las reparaciones con pruebas de aceptación acordadas.

## Restricciones de la auditoría anterior

La auditoría fue estática y de solo lectura. No se ejecutaron aplicaciones,
pruebas, compilaciones ni instaladores; tampoco se hicieron solicitudes
externas, operaciones Git remotas ni modificaciones de código. Este
documento es un resumen de traspaso y no valida en ejecución los hallazgos.
