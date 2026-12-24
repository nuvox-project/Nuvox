# Nuvox Core · Fase 0

**NUVOX RESEARCH LAB — Learn. Experiment. Build.**

Auditoría estática del 15 de diciembre de 2026 sobre nuvox-project/Nuvox, HEAD 17c995c988ea441f911b875c568fe8e7972bd05b y cambios locales. Se recomienda conservar Kotlin, Media3 y libmpv. El primer paso de aprendizaje sería una CLI Rust independiente que inspeccione cabeceras de audio y mida sus límites frente al inspector Kotlin.

## Decisiones principales

|Hallazgo|Consecuencia|
|---|---|
|Cuatro módulos Gradle y dos árboles de fuentes compartidas. Desktop incluye video y usa JNA con libmpv|Aprovechar :core JVM como referencia común. El laboratorio puede evolucionar fuera del producto|
|Los dos Android ya comparten descargador e inspector en el árbol actual|El inspector ofrece un experimento acotado con dos consumidores. Reconocer ftyp no demuestra audio válido|
|Android implementa ganancia por etiqueta, efectos y fundido solapado. Desktop compone filtros lavfi|Averiguar la señal que recibe cada salida antes de prometer Hi-Res o bit-perfect. Comparar DSP offline como segundo ensayo|
|Nuvox Connect tiene protocolo, cliente, anfitrión y pruebas en el árbol local|Falta demostrar activación desde las interfaces y funcionamiento extremo a extremo|
|La extracción, letras, importación y actualizaciones dependen de proveedores|Priorizar biblioteca y análisis local. Cambiar el lenguaje no resuelve la disponibilidad del contenido|
|No hay medidas comparativas de esta fase|Dos áreas verdes, cinco amarillas y siete rojas en 05. El color estima conveniencia de experimentar, sin predecir rendimiento|

## Guía de lectura

- [01 · Inventario y atlas de 214 fuentes Kotlin](01_INVENTARIO_TECNOLOGICO.md)
- [02 · Arquitectura y Nuvox Connect](02_ARQUITECTURA_ACTUAL.md)
- [03 · Auditoría multimedia por función](03_AUDITORIA_MULTIMEDIA.md)
- [04 · Calidad de audio y límites de verificación](04_CALIDAD_DE_AUDIO.md)
- [05 · Viabilidad de Rust en catorce componentes](05_VIABILIDAD_RUST.md)
- [06 · Rendimiento y protocolo de benchmarks](06_RENDIMIENTO_Y_BENCHMARKS.md)
- [07 · Dependencias, licencias e independencia](07_DEPENDENCIAS_Y_LICENCIAS.md)
- [08 · ReChord, BitChord, TIDAL y tecnologías de referencia](08_INVESTIGACION_RECHORD_TIDAL.md)
- [09 · Arquitectura conceptual de Nuvox Core](09_ARQUITECTURA_NUVOX_CORE.md)
- [10 · Cinco prototipos y criterio de elección](10_PRIMEROS_PROTOTIPOS.md)
- [11 · Hoja de ruta y condiciones de avance](11_HOJA_DE_RUTA.md)

## Alcance y trazabilidad

La base de Git contenía 36 entradas modificadas, una eliminación y 11 entradas sin seguimiento. Entre ellas figuran AudioContainerInspector, MusicFileDownloader en core y la caché musical. Los resultados describen el árbol local y pueden diferir de las versiones publicadas. La única alta de esta auditoría en el estado resumido es NUVOX_RESEARCH_LAB/.

La revisión combina un índice léxico, lectura dirigida de rutas críticas, historial local y consulta documental pública. No implica revisión manual línea por línea de todos los archivos. Se respetaron exclusiones de seguridad. Sin compilación, ejecución, pruebas de dispositivo, resolución completa de transitivas o comprobación binaria de licencias. La fase termina en documentación. Ninguna implementación está autorizada por este informe.