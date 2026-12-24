# 05 · Viabilidad de Rust por componente

VERDE permite un ensayo aislado. AMARILLO necesita evidencia de valor o requisitos. ROJO conserva el componente actual. Los números remiten a los localizadores de 02–04 y al atlas 01. Todas las capas de aplicación citadas son Kotlin/JVM, incluidas las llamadas a motores nativos. Una biblioteca Rust puede llamar a una interfaz adaptada, pero no consume directamente una clase Kotlin como código Rust.

## Inventario de reutilización y propuesta

|ID y componente|Actual y dependencias|Conservar y reutilizar directamente|Algoritmo transferible, integración y trabajo nuevo|
|---|---|---|---|
|1 DSP|PlaybackLevels 11–39, Android audiofx, DesktopEqualizer 27–35 y libmpv|Ajustes, curvas y efectos como control|Replicar matemáticas, escribir núcleo de bloques PCM sin estado global. Primer uso offline|
|2 Decodificación|PlaybackService 350, MpvPlayer 41, Media3 y libmpv|Ambos motores y sus ciclos de vida|Probar lector aislado de un formato con Symphonia. Reemplazar motores exigiría seek, reloj, buffers y sincronía|
|3 Metadatos|AudioContainerInspector 19–108, MediaStore, Media3|Corpus, políticas de publicación y arte|Reescribir firmas sobre slices, comparar contra Kotlin, después validar estructura y etiquetas|
|4 Descargas|MusicFileDownloader 29–225, OkHttp y workers|Reusar downloader de core y planificación Android|Conservar rangos y reintentos. Solo delegar verificación pesada por lote si aparece. Migrar exigiría otro transporte|
|5 Caché|AudioDiskCache 37–199, SimpleCache y base Media3|LRU, invalidación y ciclo de vida|Simular trazas fuera de línea. Un backend nuevo duplicaría índice, bloqueo y recuperación|
|6 Archivos|DownloadActions 161–223, DesktopMediaDownloads 18–85|Permisos, URI y ubicación final|Adaptador de lectura por bloques. Reescribir solo transformación común, sin traducir URI a rutas|
|7 Búsqueda|YTMusicApi 643–1148, Flow y HTTP|Consultas remotas y presentación incremental|Probar puntuación textual local por lote. Rehacer clientes remotos aporta escaso valor|
|8 Indexación|LibraryScreen 3841–3862, MediaStore y stores|Inventario del sistema e IDs|Crear índice derivado, incremental y descartable para catálogo local grande. Sin índice Rust previo|
|9 Bases de datos|NuvoxDataStores 25–53, JSON y StandaloneDatabaseProvider|Esquemas y propietario actual de escritura|Perfilar lecturas. Sustitución exige migrar perfiles, transacciones y versiones. Evitar dos escritores|
|10 Redes|YTMusicApi 1521–1743, NewPipe y OkHttp|Cliente, extracción y cancelación|Transportar solo resultados sanitizados al laboratorio. Migrar implica replicar compatibilidad y cambios de proveedor|
|11 Dispositivos|ConnectTransport 121–336, sockets, Android NSD|Protocolo, UI y pruebas JVM|Ensayar interoperabilidad de mensajes sintéticos. Nueva implementación duplicaría versiones, emparejamiento y revocación|
|12 Identificación|GoogleSongSearchButton 25,71 delega en otra actividad|Conservar acceso externo opcional|Crear huella y catálogo local propios a partir de PCM. No existe referencia local equivalente comprobada|
|13 Recomendación|SimilarSongsEngine 34–51, PlayStatsStore 75–105, SmartPlaylistsProvider 20–58|Semillas, reglas, estadísticas y proveedor|Nuevo ranking offline sobre datos exportados y anónimos. Reutilizar reglas de diversidad, comparar JVM|
|14 Video|TubePlayerController 1054, Media3, TubePlayerWindow 455 y libmpv|Render, combinación, reloj y hardware|Solo análisis offline de metadatos si se justifica. Motor nuevo implica decodificación, superficies y A/V|

## Decisión y coste

A significa Android y W Windows. Complejidad y mantenimiento son estimaciones cualitativas previas al experimento. Todas las pruebas deben incluir el coste de cruzar la frontera de lenguaje cuando exista.

|ID y decisión|Beneficio posible y riesgo principal|Complejidad / mantenimiento|Compatibilidad y prueba decisiva|
|---|---|---|---|
|1 VERDE|DSP determinista común, riesgo de clipping o cortes|Media offline, alta en vivo / medio|A y W con PCM acordado. Impulso, barrido, error y p99 por bloque|
|2 ROJO|Control de formato a costa de rutas maduras|Muy alta / alto|A puede perder aceleración, W duplicar mpv. PCM, seek, batería y directos|
|3 VERDE|Aprendizaje, límites explícitos y corpus común. Falsos positivos de firma|Baja para firmas / bajo aislado|A y W con bytes. Truncados, contenedores ambiguos y coste por lote|
|4 ROJO|Posible control de memoria, riesgo de romper reanudación|Alta / alto|A Worker y W JVM. Rangos, corte, hash, cancelación y bytes repetidos|
|5 ROJO|Políticas comunes, riesgo de corrupción parcial|Alta / alto|A depende de Media3 y W de mpv. Trazas, cambio de itag, cuota y reinicio|
|6 ROJO|Transformación portable, riesgo de permisos perdidos|Media / alto|A URI y W rutas. Revocación, disco lleno, Unicode y limpieza|
|7 AMARILLO|Búsqueda sin red, riesgo de peor relevancia|Media / medio|A y W. Consultas con acentos, precisión en primeras diez y latencia|
|8 AMARILLO|Menor coste por consulta, más disco y sincronización|Media / medio|A y W. Alta, baja, edición, reconstrucción, memoria y tiempo de actualización|
|9 ROJO|Consultas complejas futuras, riesgo de pérdida de estado|Alta / alto|A y W con persistencia distinta. Restauración y migración reversible por perfil|
|10 ROJO|Compartir transporte, dependencia del proveedor intacta|Alta / alto|A y W. Errores HTTP, desconexión, cancelación y equivalencia funcional|
|11 AMARILLO|Interoperabilidad futura, riesgo de incompatibilidad y privacidad|Alta / alto|A cliente, W anfitrión por demostrar. Reconexión, denegación, revocación y versiones cruzadas|
|12 AMARILLO|Reconocer biblioteca propia en privado, catálogo limitado|Alta / alto|A y W offline. Recortes, ruido, tasas distintas, falsos positivos y desconocidos|
|13 AMARILLO|Autonomía y privacidad, sesgo por escasez de datos|Media / medio|A y W. Separación temporal de entrenamiento y prueba, cobertura y diversidad por artista|
|14 ROJO|Control fino, copias de cuadros y retrasos|Muy alta / muy alto|A superficies y W ventana nativa. Cuadros perdidos, sincronía, seek, consumo y aceleración|

Un resultado favorable al algoritmo no aísla el efecto del lenguaje. Si un índice nuevo supera un barrido Kotlin, implementar el mismo índice de referencia en Kotlin antes de decidir. El inspector de 32 bytes es especialmente sensible al coste de llamada.