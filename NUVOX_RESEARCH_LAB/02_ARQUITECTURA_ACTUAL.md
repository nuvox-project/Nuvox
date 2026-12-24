# 02 · Arquitectura actual

```mermaid
flowchart BT
 A[app] --> C[core JVM]
 T[app-tube] --> C
 D[desktop] --> C
 A --> M[Media3]
 T --> M
 D --> J[JNA] --> P[libmpv]
 A -. fuentes .-> S[android-shared]
 T -. fuentes .-> S
 A -. fuentes .-> U[shared-ui]
 D -. fuentes .-> U
 T -. fuentes .-> U
 C --> N[NewPipe y HTTP]
 C --> K[DataStore y modelos]
```

Las flechas indican dependencias. Los tres consumidores comparten código, cada instalación mantiene su propio estado. El atlas de 01 permite localizar clases por archivo. Los scripts y versiones están en 01 y 07.

|Proceso|Propiedad del estado y ciclo de vida|Frontera a conservar|
|---|---|---|
|Android música|PlaybackService.kt 98–145 posee reproductores y sesión de efectos. PlaybackQueue.kt organiza la cola y Queuepersistencemanager.kt la persistencia. LibraryScreen.kt 3664 y siguientes consulta contenido local|La UI Compose controla la sesión. Vincular un analizador a una pantalla limitaría su vida a esa pantalla|
|Android Tube|MainActivity.kt 229,383,1248 gestiona presentación. TubeViewModel.kt y TubeShortsFeedGenerator.kt 30–100 mantienen feed e historial de exposición. TubePlayerController.kt 157–166,315–364,785 administra fuentes, precarga y liberación. TubePlaybackService.kt 9 integra sesión|Mantener una sola autoridad sobre posición, superficie, pausa y cambios de calidad|
|Desktop|Main.kt 426–464 convierte modelos, 1073 decide miniatura, 2142–2177 crea motor, despacha órdenes y compone filtros, 2310 monitoriza. TubePlayerWindow.kt 455 crea otro motor para video|Dos usos de MpvPlayer, con interacción nativa mediante MpvApi 19–25. No se encontró VLCJ en las dependencias actuales|

## Nuvox Connect

```mermaid
sequenceDiagram
 participant A as AndroidConnectDialog
 participant C as ConnectClient
 participant H as ConnectHost potencial
 A->>A: DNS-SD o entrada manual
 A->>C: Abrir conexión por Wi-Fi
 C-->>H: Solicitar vinculación
 H-->>C: Estado de sesión si se acepta
 A->>C: Control de reproducción o cola
```

Diagrama del diseño, sin conexión ejecutada. AndroidConnectDialog.kt 82–154 descubre y resuelve, 203–208 acepta entrada manual, 251 revoca y 281–317 emite órdenes. AndroidConnectPlayer.kt 24–89 expone instantánea, control y preparación de transferencia. ConnectTransport.kt 121, 288–307, 316–336 y 493 separa anfitrión y cliente. ConnectSession.kt 28 coordina estado, ConnectAudioAccess.kt 19 verifica acceso y ConnectLibrary.kt modela biblioteca. Preparar la transferencia de una pista no demuestra transmisión continua de PCM.

La búsqueda de AndroidConnectDialog y ConnectHost en fuentes de producción Android música y Desktop solo encontró la definición del diálogo y referencias textuales internas. No se localizó un anfitrión enlazado en Desktop ni una llamada al diálogo desde ajustes. La historia por rutas *Connect* contiene 0eeac23, c50c582 y 40a91af y pruebas ConnectTransportTest, ConnectLibraryTest y NuvoxConnectInstrumentedTest. Sin coincidencia histórica con ConnectHost bajo desktop/src/main en la búsqueda por cambios. Alcance limitado a refs locales. Clasificación provisional de integración incompleta. Antes de ampliarla hay que demostrar entrada UI, consentimiento de ambos extremos, caducidad, revocación y reconexión en una LAN de prueba.

## Puntos de acoplamiento

La resolución devuelve direcciones temporales y la descarga puede rechazar una selección. Mantener juntos identidad de pista, calidad y representación evita confundir una URL renovada con bytes equivalentes. La biblioteca conoce perfiles y tipos propios. Un prototipo independiente debería recibir bytes o PCM y devolver observaciones sin conocer cuentas, Android Context o rutas privadas.