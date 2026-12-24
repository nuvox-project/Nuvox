# 10 · Cinco prototipos independientes

Todos son diseños para un laboratorio futuro sin Gradle de producción, cuentas, red ni reproductor real. Dificultad relativa a una CLI local. Se permite concluir que Kotlin es suficiente.

|Prototipo|Objetivo, aprendizaje y aplicación|Dificultad y dependencias propuestas|Riesgo, pruebas y éxito|Integración posible|
|---|---|---|---|---|
|1 Inspector de cabeceras|Clasificar prefijos y separar evidencia de certeza. Aprender slices, enums, límites y errores. Útil a ambos workers|Baja. Rust std y corpus sintético, referencia Kotlin independiente|Confundir contenedor y códec. Comparar todos los vectores, rechazar entradas insuficientes sin pánicos y documentar cada ambigüedad|Informe previo a publicación, solo si mejora la decisión o la mantenibilidad|
|2 Ganancia y fundido|Aplicar ReplayGain y mezcla de potencia constante. Aprender dB, amplitud y estado por bloque. Contrastar PlaybackLevels 11–39|Baja a media. std, PCM sintético y referencia matemática f64|Clipping, desfase o discontinuidad. Barrer progreso, señales iguales y opuestas y bloques partidos. Error absoluto propuesto hasta 0,00001 en señales unitarias y picos reportados|Oráculo de pruebas para efectos Android y Desktop|
|3 Analizador espectral|Estimar frecuencia dominante y energía. Aprender ventanas, resolución y fuga. Preparar visualización local|Media. RustFFT tras revisión o DFT pequeña de referencia, PCM generado|Escala engañosa. Probar silencio, seno centrado, dos tonos y señal entre bins. Pico en bin esperado para tonos centrados y paridad con DFT dentro de tolerancia prefijada|Análisis offline de archivos y futura visualización desacoplada|
|4 Lector de etiquetas|Extraer título, artista y ganancia sin cargar portadas completas. Aprender lectura incremental y texto. Complementar LocalAudioArtwork 100|Media. std para subconjunto ID3v2 documentado, lector independiente para contraste|Tamaños corruptos y codificaciones. Probar etiquetas ausentes, truncadas y Unicode. Coincidencia exacta del subconjunto y límites de memoria respetados|Enriquecer biblioteca local sin gestionar MediaStore|
|5 Mix local reproducible|Ordenar historial sintético por afinidad, novedad y diversidad sin proveedor. Aprender ranking y evaluación|Media. std, catálogo artificial y baseline Kotlin con mismas reglas|Repetición y sesgo. Comparar con popularidad, separar eventos por fecha, probar historial vacío y empates. Exigir determinismo, cero duplicados y diversidad sin degradar el umbral de relevancia predefinido|Alternativa local opcional a SimilarSongsEngine 51|

## Elección del primer experimento

El inspector tiene una referencia breve, casos de prueba existentes y dos consumidores independientes. DSP enseña más sobre señal, pero exige además acordar escala y tolerancias. FFT añade dependencia, etiquetas amplían la superficie de entrada y el mix requiere definir relevancia. La mayor ventaja del inspector es poder distinguir en poco tiempo una mejora de clasificación de una diferencia de rendimiento.

**Pregunta primaria**. ¿Puede un lector acotado reproducir las decisiones del inspector actual e indicar cuándo esas decisiones exceden la evidencia disponible?

|Conjunto|Resultado esperado en modo compatible|Evaluación independiente|
|---|---|---|
|Longitudes 0–15 y prefijos truncados|Sin detección por debajo de 16|Diferenciar datos insuficientes de formato desconocido|
|ftyp válido, EBML, OggS, ID3, tramas MPEG y AAC|Repetir reglas de AudioContainerInspector.kt 43 y siguientes|Indicar familia probable y si realmente se verificó una pista|
|MP4 de video, Matroska ambiguo, ID3 sin audio posterior|Registrar incluso coincidencias débiles de Kotlin|Ninguna afirmación de audio confirmado solo por firma|
|HTML, manifiestos, ruido y tamaño declarado extremo|Comparar caso por caso|Sin lecturas fuera del límite, reserva controlada o caída|
|Archivos con iguales primeros 32 bytes y cuerpos distintos|Idéntica clasificación por prefijo|Explicar por qué falta información para decidir integridad|

Punto de partida documental en core/src/test/kotlin/com/marco/nuvox/data/AudioContainerInspectorTest.kt 14,30,46,55 y core/src/main/kotlin/com/marco/nuvox/data/AudioContainerInspector.kt 19–108. Ambos están fuera del índice en este corte. Congelar su revisión antes de comparar. Generar datos propios. Los cuatro recursos de app/src/androidTest/assets/local-artwork requieren confirmar derechos antes de trasladarlos.

```mermaid
flowchart LR
 C[Corpus con verdad conocida] --> K[Referencia Kotlin]
 C --> R[Inspector Rust]
 K --> P[Paridad de decisiones]
 R --> P
 R --> V[Validez frente al contenido]
 P --> I[Informe]
 V --> I
```

**Cierre**. Exigir paridad completa en modo compatible dentro del corpus especificado, cero fallos de proceso, tabla de divergencias del modo descriptivo y tiempos separados de lectura y cálculo según 06. Una mejora por leer más bytes pertenece a otro algoritmo y merece otro control Kotlin. No se exige ganar en velocidad para aprender. Sin ventaja práctica adicional, archivar la CLI y conservar producción intacta.