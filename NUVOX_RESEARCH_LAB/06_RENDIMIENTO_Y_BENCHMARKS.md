# 06 · Rendimiento y benchmarks

No se ejecutaron aplicaciones ni pruebas. Hay operaciones y límites demostrables, sin regresiones cuantificadas. Las cifras siguientes son parámetros de diseño o constantes del código.

|Hecho observable|Hipótesis y riesgo|Medición futura|
|---|---|---|
|PlaybackService 63–65,377,598–631 mantiene dos reproductores durante fundido, paso 40 ms y sondeo 80 ms|CPU, memoria, batería, discontinuidad al transferir foco|Repetir lista local con y sin solape. CPU por proceso, PSS, energía por minuto, huecos en captura, pico, retraso entre orden y salida|
|MusicFileDownloader 29–30,97–187 usa hasta seis fragmentos concurrentes de 512 KiB|3 MiB de carga útil si seis bloques completos coexisten. No equivale al heap. Más conexiones pueden empeorar redes lentas|Comparar concurrencia 1, 2 y 6. Tiempo, bytes útiles y repetidos, RSS, GC y cancelación|
|AudioDiskCache 68–86,136–199 administra expulsión y parciales|Presión de disco, fallos al cambiar formato, espera de I/O|Repetir cola fría, caliente y con cuota saturada. Aciertos por bytes, escrituras, tiempo bloqueado, contenido íntegro|
|TubePlayerController 342–364 y 1054 anticipa y combina pistas|Trabajo descartado en Shorts, latencia y desincronización|Secuencia fija de 30 deslizamientos, registro de primer cuadro, bytes abandonados, cuadros tardíos y diferencia A/V|
|Main 326–327 lee un archivo completo. MpvPlayer 19–45 usa JNA|Picos al crecer archivo, memoria nativa invisible al heap JVM, manejo de cierre|Variar tamaño, repetir apertura y cierre 100 veces. Separar memoria privada, heap, identificadores, hilos y errores nativos|
|Desktop prepara DLL y Apertium. Android ofrece APK por ABI|Nuevo runtime o símbolos duplicados aumentan distribución e inicio|Misma variante y compresión. Bytes de APK universal y por ABI, MSI e instalación, tiempo frío a UI y a audio|
|AudioContainerInspector 19–43 lee un prefijo acotado|FFI e I/O pueden dominar el cálculo|Medir prefijos residentes, lectura de archivo y proceso completo por separado|

## Protocolo propuesto

1. Congelar versión, hashes de corpus, semilla, opciones, compilador, CPU, sistema, JDK 17, ABI, energía y temperatura. Usar el mismo teléfono para ambas variantes Android y la misma PC x64 para ambas Windows. Sin comparar lenguajes entre máquinas. Deshabilitar tareas ajenas y normalizar brillo, volumen y salida.
2. Baseline Kotlin y Rust optimizados, misma precisión, algoritmo, validaciones y orden de entrada. Comparar primero resultados por elemento. Para el inspector usar longitudes 0–40, cabeceras ambiguas y lotes de 1, 64 y 4096. Acumular checksum observable. Para DSP usar iguales muestras estéreo, bloques 128, 512 y 2048 y tasas 44,1/48/96 kHz. Medir error máximo y RMS.
3. Separar proceso frío, núcleo caliente y adaptador JVM completo. En cada escenario caliente proponer cinco rondas de calentamiento y al menos treinta pares de lotes cronometrados alternando aleatoriamente AB y BA con semilla fija. Ampliar calentamiento si JIT sigue variando. Usar reloj monotónico y lotes de duración suficiente. Para percentiles extremos reunir miles de eventos y declarar recuento.
4. Red bajo servidor local de contenidos propios con latencia, ancho de banda y fallos repetibles. Probar Range correcto, servidor que lo ignora, corte, cambio de representación y respuesta inválida. Separar caché vacía de precargada en directorios de prueba. Nunca reutilizar sesiones reales.
5. En futuras pruebas de integración usar trazas Android de frames, GC, CPU y audio, y contadores Windows de proceso y memoria nativa. Perfilar en corrida distinta del cronometraje. Para batería repetir intervalos largos y controlar temperatura. Para latencia distinguir pulsación, estado READY y primera muestra física mediante bucle de captura.
6. Registrar por ejecución ID, commit, hash de entrada, plataforma, variante, orden, caché, operaciones, tiempo, resultado, memoria, GC, energía y fallos. Publicar mediana, p95, dispersión e intervalo bootstrap del 95 % sobre diferencias pareadas. Conservar atípicos y explicar exclusiones predefinidas.

```mermaid
flowchart LR
 A[Corpus idéntico] --> B{Paridad}
 B -->|Falla| C[Explicar divergencias]
 B -->|Pasa| D[Medir núcleo]
 D --> E[Medir copias y empaquetado]
 E --> F[Decisión por plataforma]
```

Antes de medir, definir el mínimo beneficio útil para el caso de uso y el presupuesto de distribución. Para DSP el plazo nominal de un bloque es muestras por canal dividido por frecuencia. Exigir margen para el resto de la cadena y ausencia de cortes en la prueba. Si el intervalo incluye mejoras y regresiones relevantes, resultado inconcluso. Si el coste total supera la alternativa Kotlin, conservarla aunque el núcleo Rust sea más rápido.