# 09 · Arquitectura conceptual de Nuvox Core

Mantener el actual :core como biblioteca JVM de producto. Reservar el nombre Nuvox Core para una investigación independiente, inicialmente una CLI y una biblioteca pequeña. Recomiendo otro repositorio para separar compilación, versiones, experimentos y entregas. El coste adicional sería coordinar contratos, avisos y compatibilidad binaria. No se creó ese repositorio.

```mermaid
flowchart TD
 CLI[nuvox-cli de laboratorio] --> META[nuvox-metadata]
 CLI -. futuro .-> DSP[nuvox-dsp]
 CLI -. futuro .-> CODEC[nuvox-codec opcional]
 CODEC --> PCM[Contrato PCM]
 DSP --> PCM
 A[Android música] -. opcional .-> SDK[Adaptador JVM futuro]
 T[Android Tube] -. opcional .-> SDK
 W[Desktop] -. opcional .-> SDK
 SDK --> META
 SDK -. futuro .-> DSP
 A --> K[core Kotlin]
 T --> K
 W --> K
```

Las líneas punteadas indican extensiones condicionadas. Ninguna flecha del laboratorio es una dependencia actual.

|Módulo propuesto|Decisión y responsabilidad|
|---|---|
|nuvox-cli|Primero. Entrada desde archivo local permitido o corpus sintético, salida determinista y códigos de error|
|nuvox-metadata|Primero. Inspección de bytes acotados. Distinguir familia del contenedor, pistas y confianza|
|nuvox-audio|Por ahora especificación de bloque PCM, canales, tasa y formato. Extraer biblioteca solo con dos consumidores|
|nuvox-dsp|Segundo ensayo offline de ganancia, envolvente y análisis sin dispositivo|
|nuvox-codec|Adaptador opcional si el experimento necesita PCM desde archivos comprimidos. Sin motor completo|
|nuvox-sdk|Diferir hasta demostrar dos consumidores. Contrato versionado, carga opcional y alternativa Kotlin|
|nuvox-cache|Conservar AudioDiskCache 136–199. Evaluar simulación de políticas sin segundo almacén|
|nuvox-download|Conservar MusicFileDownloader 97–225. Posible consumidor de inspección por lotes|
|nuvox-network|Conservar YTMusicApi y OkHttp en JVM. No introducir acceso HTTP en el inspector|
|nuvox-library|Solo si un índice derivado mejora búsqueda local con datos representativos|
|nuvox-fingerprint|Supeditado a catálogo legítimo y capacidad de rechazar desconocidos|
|nuvox-smartmix|Probar ranking local desde registros sintéticos sin mover perfiles|
|nuvox-connect|Primero verificar enlaces y sesiones existentes de 02. Evitar dos protocolos|
|nuvox-video|Mantener TubePlayerController y MpvPlayer. Diferir procesamiento propio|

## Contratos antes de la integración

- **Inspector**. El consumidor abre el recurso y entrega bytes de solo lectura con longitud explícita. Devolver versión, familia probable, evidencia y estado entre reconocido, insuficiente, desconocido o inválido. Una pista de audio confirmada requiere inspección estructural adicional. Separar la decisión de publicar de la detección.
- **PCM**. Proponer f32 entrelazado, tasa explícita, orden de canales, cantidad de cuadros y política para valores no finitos. Preservar estado de filtro entre bloques y reiniciarlo al saltar. Documentar si hay copia, alineación y latencia. Sin I/O dentro del procesamiento.
- **FFI**. Comparar UniFFI para resultados estructurados y JNI para lotes en Android. Evaluar ABI C con JNA en Desktop. Memoria prestada válida solo durante la llamada, liberación por el mismo propietario, errores explícitos y ningún pánico cruzando la frontera. Acotar longitudes y multiplicaciones, revisar cada uso de unsafe y probar cancelación y llamadas concurrentes. Ningún puntero persistente a memoria gestionada.
- **Privacidad**. Mantener permisos, sesiones y acceso al sistema en el consumidor. Pruebas sin red y sin datos de usuarios. Registrar categorías y tamaños, nunca rutas privadas ni URLs de reproducción.

## Integración condicional

1. Windows x64 como banco de pruebas de CLI. Si se justifica, comparar lotes desde JVM sin cambiar la ruta JNA de MpvPlayer.
2. Android música en modo comparación sobre temporales de MusicDownloadWorker 80. La decisión vigente sigue en Kotlin. Medir tiempo total, RAM, tamaño por ABI y errores de carga.
3. Android Tube en TubeDownloadWorker 109–157 solo tras validar diferencias entre audio y MP4 con video. Mantener mux, servicios y ExoPlayer.
4. Para DSP en vivo exigir acceso estable a PCM y demostrar que no duplica efectos. Si la integración requiere reemplazar el motor, volver a análisis offline. Conservar desactivación independiente por plataforma y revertir retirando el adaptador.