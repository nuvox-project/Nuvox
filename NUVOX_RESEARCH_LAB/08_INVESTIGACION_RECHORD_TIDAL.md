# 08 · Agenda comparativa de investigación

Consultas de documentación pública, sin clonar, instalar ni incorporar terceros. Los enlaces apuntan a proyectos vivos. Fijar una revisión y revisar licencia por archivo antes de cualquier reutilización.

## Identidad

El repositorio [dabestakoh/ReChord](https://github.com/dabestakoh/ReChord) se presenta como reproductor Android orientado a música local y calidad. Su relación de fork enlaza directamente con [kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord). Esa relación y la descripción coinciden con el contexto. Se toma esta pareja como referencia de trabajo. Ambos declaran GPL-3.0. No se verificaron afirmaciones comerciales o de fidelidad con hardware.

|Referencia|Pregunta sobre Nuvox|Evidencia a producir después|
|---|---|---|
|ReChord|¿Dónde distingue metadatos de fuente, formato decodificado y salida USB frente a PlaybackService 350–409 y Headphonesresume 20–21?|Mapa de rutas y permisos, pruebas de negociación y captura digital con efectos apagados. Separar etiquetas UI de identidad de muestras|
|BitChord|¿Qué proviene del proyecto base y qué añade el fork?|Comparar commits relacionados, capas de cola, importación, etiquetas y recuperación. Contrastar con PlaybackQueue 819–846 y LibraryScreen 3841–3862|
|[TIDAL API y SDK](https://developer.tidal.com/documentation/api-sdk/api-sdk-overview)|¿Cómo separa catálogo, autorización y reproductor? La documentación limita la reproducción de terceros al módulo Player del SDK|Diagrama conceptual de capacidades para YTMusicApi. Sin presuponer permisos, acceso PCM, gratuidad o integración|
|[TIDAL Connect](https://tidal.com/connect)|¿Qué percibe el usuario al elegir destino y controlar la sesión?|Comparar descubrimiento, dispositivo que reproduce, control, desconexión y continuidad con ConnectSession. La página pública no acredita acceso al protocolo interno|
|[Symphonia](https://github.com/pdeljanov/Symphonia)|¿Cuándo basta identificar contenedor y cuándo conviene demultiplexar o decodificar?|Matriz de características habilitadas, seek, tags, archivos dañados, PCM y peso por formato. Revisar MPL-2.0|
|[FFmpeg](https://www.ffmpeg.org/legal.html)|¿Qué filtros y formatos necesita DesktopEqualizer 27–35?|Documentar build exacta, filtros disponibles y comparación contra vectores de referencia. Revisar GPL, LGPL y componentes opcionales|
|[libmpv](https://github.com/mpv-player/mpv/blob/master/Copyright)|¿Qué puede observarse sin cambiar motor?|Inventario de propiedades de formato de entrada, salida, sincronía y aceleración frente a MpvPlayer 19–107. Comprobar versión de API de la DLL|
|[GStreamer](https://gstreamer.freedesktop.org/documentation/frequently-asked-questions/licensing.html)|¿Ayudaría una tubería explícita a experimentar con PCM?|Diseñar en papel fuente, conversión, filtro y salida. Evaluar coste de plugins, distribución LGPL y licencias de bibliotecas enlazadas|
|[UniFFI](https://github.com/mozilla/uniffi-rs)|¿Conviene generar bindings para informes de metadatos?|Comparar ergonomía Kotlin, errores, tamaños, copias y empaquetado. Revisar MPL-2.0 y archivos generados|
|[JNI](https://developer.android.com/training/articles/perf-jni)|¿Cuánto cuesta pasar lotes desde JVM?|Medir una llamada vacía, un bloque y lotes, referencias y cancelación. Comparar con JNA ya usado en Desktop|
|[NDK](https://developer.android.com/ndk)|¿Cómo entregar binarios nativos a partir de API 24?|Matriz de ABIs de app/build.gradle.kts 72–78, símbolos, alineación, carga, tamaño y fallback por dispositivo|
|[RustFFT](https://docs.rs/crate/rustfft/latest) y DSP propio|¿Qué coste tienen planificación, ventana y ejecución?|Comparar con DFT de referencia en señales pequeñas y FFT equivalente en pruebas de rendimiento. Revisar MIT o Apache-2.0, SIMD, precisión y memoria temporal|

Orden sugerido de lectura posterior. Primero comparar ReChord y su base, luego inspector frente a Symphonia, después DSP y finalmente adaptadores. Estudiar TIDAL como referencia de experiencia de usuario sin depender de sus servicios. Los proveedores y sus condiciones pueden cambiar. No se copiaron implementaciones.