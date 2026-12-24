# 11 · Hoja de ruta

Estado actual al cierre de la fase 0. Ningún paso posterior se inició. Cada fase requiere decisión explícita antes de modificar productos o instalar herramientas.

|Fase propuesta|Trabajo y evidencia de salida|Condición de pausa o descarte|
|---|---|---|
|0 · Auditoría|Doce documentos, atlas de producción, riesgos y alternativas|Sin mediciones de ejecución ni inventario binario certificado|
|1 · Inspector aislado|Con nueva instrucción, acordar repositorio, licencia, herramientas y corpus. Fijar referencia Kotlin y ejecutar los dos modos de 10|Si el prefijo es insuficiente, reportar incertidumbre. No ampliar el alcance silenciosamente|
|2 · Comparación|Aplicar 06 a CLI y núcleo residente. Publicar entradas, hashes, diferencias y costes por lote|Si solo mejora el algoritmo, comprobar primero la alternativa Kotlin con igual algoritmo|
|3 · DSP offline|Prototipos 2 y 3 con PCM propio. Validar precisión, estabilidad, picos y coste|Descartar tiempo real si no hay margen, acceso PCM o control de efectos duplicados|
|4 · Integración de laboratorio|Comparar bindings fuera de las aplicaciones. JVM Windows x64 y Android de prueba por ABI. Informar tamaño y comportamiento sin binario|Detener si no hay recuperación JVM, propiedad clara de memoria o licencias acreditadas|
|5 · Piloto opcional|Solo bajo autorización adicional. Un consumidor por vez, comparación sin afectar decisiones y desactivación probada|Cualquier pérdida de datos, inestabilidad o regresión relevante obliga a volver al camino actual|

## Preguntas pendientes por prioridad

1. **Evidencia de formato**. Medir falsos positivos del inspector frente a contenido conocido. Determinar si verificar pista y duración compensa el coste.
2. **Entrega Windows**. Identificar procedencia y configuración de libmpv y componentes incorporados. Verificar avisos y fuentes de Apertium y dependencias por versión. Resolver el grafo Gradle únicamente en una fase que permita hacerlo.
3. **Audio real**. Probar reproducción local y remota por separado. Incluir cambio de salida, foco, cola sin pausas, ReplayGain, silencio, USB, Bluetooth y reproducción con pantalla apagada. Aislar fallos del proveedor de los del motor.
4. **Video**. Confirmar directos por cliente, resolución recibida, decodificador real, pérdida de cuadros, recuperación y sincronización de pistas. Revisar si el cliente musical necesita extensiones adicionales.
5. **Connect**. Rastrear activación y anfitrión antes de proponer portabilidad. Validar emparejamiento y revocación en entorno controlado. La presencia de pruebas no demuestra disponibilidad para el usuario.
6. **Independencia**. Catalogar funciones que arrancan sin red ni modelos descargados. Priorizar biblioteca y análisis local antes que nuevas integraciones externas.

## Control de alcance

Se consultó código, declaraciones de compilación, rutas de pruebas, historia local por nombres y documentación pública. No se abrió el archivo de clasificación protegido ni archivos de credenciales. No se inspeccionaron datos de sesión. No se ejecutó Gradle, el empaquetado, scripts del proyecto, aplicaciones ni benchmarks. No se instaló Rust ni se descargaron proyectos. No hubo edición de código, cambio de rama, commit o publicación.

La verificación por git status -s compara rutas y estados. No equivale a una comparación criptográfica del contenido previo de archivos que ya estaban modificados. Las referencias de línea pueden desplazarse en un árbol con trabajo pendiente.

**Decisión pendiente de nueva instrucción**. Autorizar o descartar exclusivamente el experimento 1. Conservar los tres clientes y sus motores actuales durante el ensayo.