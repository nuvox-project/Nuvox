# 04 · Calidad de audio

La calidad seleccionada, la señal decodificada y la señal que llega al conversor son tres observaciones distintas. En esta auditoría solo se pudo reconstruir la política de selección y parte del procesamiento.

```mermaid
flowchart LR
 Y[Proveedor] --> R[Selección de representación]
 R --> C[Bytes HTTP o caché]
 L[Archivo local] --> D
 C --> D{Decodificación}
 D --> A[Media3 y efectos de sesión] --> O[Salida Android]
 D --> P[libmpv y filtros lavfi] --> W[Salida Windows]
 O --> H[Dispositivo]
 W --> H
```

## Selección y preservación

1. PlaybackQueue.kt 819,846 y desktop Main.kt 1420,2527 llaman a YTMusicApi.getAudioUrl. En YTMusicApi.kt 1469–1576 se prefiere audio original disponible, se pueden saltar intentos rechazados y se ordena por AudioQuality.rank. AudioQuality.kt 3–12 define HIGH, NORMAL 128 y DATA_SAVER 64 kb/s. Dentro del objetivo prioriza mayor tasa, por encima penaliza tasas más altas. Si solo hay tasas superiores puede exceder el objetivo. Una tasa desconocida recibe prioridad mínima.
2. getDownloadAudioUrl y la ordenación 1536–1574 favorecen M4A para descarga antes de comparar bitrate. El respaldo InnerTube 1606–1743 filtra MIME y usa bitrate con una bonificación en HIGH. Una misma pista puede producir bytes diferentes según la ruta. La tasa no expresa frecuencia de muestreo, bits por muestra ni fidelidad entre códecs.
3. MusicFileDownloader.kt 156–187,225 escribe datos sin etapa de codificación visible. AudioContainerInspector.kt 7–11,19–108 admite firmas tratadas como M4A, WebM, Ogg, MP3 o AAC. Lee hasta 32 bytes del archivo y exige al menos 16. ftyp también aparece en video MP4, EBML puede ser Matroska e ID3 no valida las tramas siguientes. La decisión es una hipótesis de formato. No se capturaron muestras del proveedor ni se confirmó AAC, Opus u otro códec para una sesión particular.
4. Android entrega fuentes a ExoPlayer y usa la sesión de audio del sistema. No se identificó decodificador PCM propio ni un sumidero USB exclusivo en PlaybackService.kt 275–377. La ruta estándar puede pasar por decodificador de plataforma y AudioTrack. No se observó el sumidero efectivo. Desktop Main.kt 2142–2179 entrega órdenes a libmpv mediante JNA. El backend físico y el formato negociado quedan sin verificar.

## Qué puede cambiar las muestras

|Punto|Hecho estático|Límite de la conclusión|
|---|---|---|
|Fuente|La selección opera sobre representaciones publicadas|Una fuente con pérdida ya descartó información. Guardarla como FLAC después no la recupera|
|Android|PlaybackService.kt 392–409 busca REPLAYGAIN_TRACK_GAIN en VorbisComment, TextInformationFrame e InternalFrame. PlaybackLevels.kt 11–15 convierte dB a amplitud con 10 elevado a dB/20 y recorta entre −24 y 0. Servicio 605,714 lo condiciona a normalización|Un valor positivo o inválido deja ganancia unitaria. Falta demostrar lectura por álbum y control de pico. Es ganancia por etiqueta, sin medición LUFS acreditada|
|DSP Android|Equalizercontroller.kt 104–212,296–348 configura efectos dependientes del dispositivo. PlaybackService.kt 598–631 mezcla y 790 cambia velocidad|Un fundido de potencia constante puede sumar picos de señales correlacionadas. Medir saturación. Precargar no garantiza continuidad a nivel de muestra|
|DSP Desktop|DesktopEqualizer.kt 27–35 compone diez bandas, dynaudnorm opcional y volumen en dB. Main.kt 2176–2179 aplica la configuración|Normalización dinámica distinta de la política Android. Confirmar disponibilidad de filtros de la DLL y respuesta real|
|Sistema y enlace|Headphonesresume.kt 20–21 contempla USB y A2DP|Mezclador, controlador, ruta Bluetooth, DAC y volumen pueden alterar la señal. No hay evidencia de tasa fija, profundidad final, códec Bluetooth efectivo ni ausencia de remuestreo|

No se demostró una transcodificación con pérdida añadida por la descarga de música. Tampoco se puede excluir conversión de formato, remuestreo o cuantización dentro del reproductor, sistema o enlace. Una modificación de ganancia no implica otra compresión perceptual.

## Investigación viable

|Capacidad|Siguiente verificación y criterio|
|---|---|
|FLAC y Hi-Res|Separar importación local, detector de descarga y decodificador. Probar FLAC válido de 16/44,1 y 24/96, incluyendo seek y portada. Comparar PCM decodificado con referencia y consultar formato de salida. No figura FLAC en el enum del inspector|
|ReplayGain|Probar tags ID3 y Vorbis con signo, decimal, ausentes, mal formados, álbum y pico. Comparar amplitud y transición al siguiente tema|
|LUFS|Medidor offline con vectores de sonoridad integrada, silencio, compuertas y pico real. Separar análisis, persistencia y aplicación. Evitar doble normalización|
|Bit-perfect y DAC USB|Desactivar efectos, fundidos, ajustes de velocidad y ganancia. Usar PCM conocido, negociar formato, capturar digitalmente después del mezclador cuando sea posible, alinear y comparar muestras. Si solo hay captura analógica, no certificar identidad. Repetir por ruta y equipo|
|EQ paramétrico|Probar biquads con frecuencia, Q y ganancia. Medir impulso, respuesta, margen, estabilidad y cambios sin clics frente a Kotlin y filtros existentes|
|FFT y DSP|Empezar con PCM offline, ventana y escala explícitas, tono centrado y entre bins, barrido y silencio. Publicar espectro a menor frecuencia que el audio. Evitar asignaciones, espera y FFI por muestra en tiempo real|

Decisión recomendada de producto para investigación posterior. Mostrar por separado datos de origen, procesamiento activo y salida observada. Marcar como desconocido cada dato ausente.