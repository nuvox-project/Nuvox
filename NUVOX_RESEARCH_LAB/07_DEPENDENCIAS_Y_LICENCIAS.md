# 07 · Dependencias, licencias e independencia

## Inventario de entrega

|Componente|Declaraciones verificadas y puntos de revisión|
|---|---|
|core/build.gradle.kts 23–37|jsoup 1.22.2 interno. API exportada de coroutines-core 1.10.2, serialization-json 1.7.3, OkHttp 4.12.0, datastore-preferences-core 1.1.1 y NewPipeExtractor v0.26.5. org.json 20240303 compileOnly y de prueba. Los consumidores reciben las dependencias api de core|
|app y app-tube|Scripts 128–178 y 108–152. WorkManager 2.12.0, BOM Compose, Activity, Material3, UI, gráficos, AndroidX Core, Lifecycle Runtime y Runtime Compose 2.11.0, Serialization, Media3 1.11.1 ExoPlayer/session/common/ui, Coil Compose 2.7.0, iconos extendidos, NewPipe repetido. Testing JUnit, Espresso y Compose. Herramientas UI debug|
|Solo app entre Android|DataStore Preferences 1.3.0, Navigation Compose 2.7.7, Media3 datasource/database, Palette 1.1.0, ML Kit translate 17.0.3 y language-id 17.0.6. Verificar convergencia de DataStore con core|
|Solo Tube entre Android|Media3 exoplayer-hls y exoplayer-dash, ViewModel Compose 2.8.7 y tooling-preview|
|desktop/build.gradle.kts 37–49|Compose currentOs y Material3, iconos 1.7.3, JNA y plataforma 5.15.0, org.json 20240303, jsoup 1.22.2, language-detector 0.6. En build local aparece skiko-awt-runtime-windows-x64-0.9.22.2.jar. Artefacto previo, sin demostrar versión resuelta actual|
|Distribución|gradle/wrapper/gradle-wrapper.properties 5 selecciona Gradle 9.6.0. desktop/prepare-windows-runtime.ps1 8–10,33–53 espera native/win-x64/libmpv-2.dll, presente localmente y fuera de git ls-files desktop/native. Prepara Apertium y datos eng-spa desde fuentes externas con hashes previstos|

El [POM publicado de OkHttp 4.12.0](https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp/4.12.0/bundle) identifica Okio como transitiva. Repetir declaraciones no demuestra duplicación binaria. No hubo POM legible en las ubicaciones de caché estándar consultadas. El grafo final por variante, sustituciones, licencias de cada JAR/AAR y contenido de los binarios requieren en otra fase informe de resolución y lista de materiales por APK y MSI.

## Licencias y procedencia

|Elemento|Evidencia y acción antes de redistribuir|
|---|---|
|Nuvox|LICENSE 1–3,134–151,208–267 contiene GPLv3. Conservar avisos, identificar cambios y documentar entrega del código fuente correspondiente conforme a la modalidad de distribución. Ver [texto GPLv3](https://gcc.gnu.org/onlinedocs/libstdc++/manual/appendix_gpl.html). No deducir autorización de versiones posteriores solo por el título|
|[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)|Proyecto GPL-3.0. Verificar tag, cambios locales, avisos y fuentes correspondientes al artefacto efectivo de JitPack|
|[mpv](https://github.com/mpv-player/mpv/blob/master/Copyright) y [FFmpeg](https://www.ffmpeg.org/legal.html)|mpv distingue configuración GPL y modo LGPL. FFmpeg depende de componentes y opciones, incluidas combinaciones no redistribuibles. Obtener origen, hash, opciones, licencias y fuentes de la DLL exacta. El nombre de la DLL no determina su régimen|
|Apertium, datos y auxiliares|El script contempla COPYING y copyright del par. Verificar por separado ejecutables, DLL auxiliares, modelos y textos que realmente acompañan el MSI|
|SDK y recursos|Revisar términos de ML Kit y modelos, JDK incluido, iconos, arte y muestras antes de reutilizar. No extrapolar la licencia de Nuvox a material de terceros|
|Laboratorio|Registrar versión, procedencia, SPDX, copyright, cambios, enlace, avisos y obligación de fuentes por cada dependencia y transitiva. Una interfaz FFI o un repositorio separado no resuelve por sí solo la compatibilidad|

Revisión preliminar documental, sin certificación legal o de seguridad.

## Qué sigue dependiendo de terceros

|Proveedor y localizador|Fallo posible|Alternativa o degradación|
|---|---|---|
|YouTube, YouTube Music, NewPipe e InnerTube. YTMusicApi 643,1521–1743,1972,3322|Cambios de respuesta, caducidad y limitaciones por región|Reproducir archivos propios y descargas autorizadas verificadas. Preservar listas aunque una fuente falle|
|SpotifyPlaylistImporter 53–91 y YouTubePlaylistImporter|Cambios del sitio o acceso a listas|Importación local de listas exportadas y resolución manual. Importar referencias no concede acceso al audio|
|Lyricsrepository 81,296–328 y LyricsProviders 56,378–380,627–628|LRCLIB, SimpMusic, KuGou y YouTube pueden fallar o discrepar|Letras sincronizadas locales con permiso, caché autorizada y opción de desactivar consultas|
|SponsorBlockApi 44 y GoogleSongSearchButton 71|Segmentos o aplicación externa indisponibles|Continuar reproducción y omitir función opcional. Huellas locales solo para catálogo conocido|
|ML Kit Android y DesktopBundledApertium|Disponibilidad de modelos y runtime|Probar sin red desde instalación limpia y con modelos preparados. Medir cobertura por idioma|
|UpdateChecker 48,147 y version.json|GitHub y repositorios de entrega separados|No bloquear funciones locales por fallo de actualización. Validar procedencia por artefacto|

Motor, catálogo y distribución son dependencias distintas. Metadatos, análisis PCM, estadísticas y ranking sobre datos disponibles pueden operar sin servicio pago. Verificar en modo avión con perfil nuevo y luego poblado. La sustitución de un motor no genera derechos, catálogo, letras ni recomendaciones remotas.