<div align="center">

<img src="docs/logo.png" alt="Logo de Nuvox" width="110" />

# Nuvox

**Cliente open-source y sin anuncios de YouTube, YouTube Music, Podcasts y Audiolibros para Android y Windows.**

[![Sitio Web](https://img.shields.io/badge/Sitio%20Web-GitHub%20Pages-1db954?style=for-the-badge&logo=githubpages&logoColor=white)](https://nuvox-project.github.io/Nuvox/)
[![Licencia GPL-3.0](https://img.shields.io/github/license/nuvox-project/Nuvox?style=for-the-badge&color=2ecc71)](LICENSE)
[![Nuvox Android](https://img.shields.io/github/v/release/nuvox-project/Nuvox-Android?style=for-the-badge&color=1db954&label=Android)](https://github.com/nuvox-project/Nuvox-Android/releases/latest)
[![Nuvox Tube](https://img.shields.io/github/v/release/nuvox-project/Nuvox-Tube?style=for-the-badge&color=3498db&label=Tube)](https://github.com/nuvox-project/Nuvox-Tube/releases/latest)
[![Nuvox Desktop](https://img.shields.io/github/v/release/nuvox-project/Nuvox-Desktop?style=for-the-badge&color=5167cc&label=Desktop)](https://github.com/nuvox-project/Nuvox-Desktop/releases/latest)
[![Cafecito](https://img.shields.io/badge/Apoyar-Cafecito-00A8E8?style=for-the-badge)](https://cafecito.app/nuvoxproject)
[![Ko-fi](https://img.shields.io/badge/Support-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/nuvoxproject)

<br />

<img src="docs/banner-hero.png" alt="Nuvox en Windows y Android" width="900" />

</div>

---

## Ecosistema Nuvox

Nuvox reúne **tres aplicaciones** que comparten un núcleo común en Kotlin (`:core`), diseñadas para ofrecer reproducción fluida, sin publicidad y con control total sobre tu experiencia:

| Aplicación | Módulo | Versión actual | Plataforma | Enfoque | Descarga |
| :--- | :---: | :---: | :---: | :--- | :---: |
| **Nuvox Android** | `:app` | `v3.0.8` | Android | Música, podcasts, audiolibros, letras sincronizadas y modo karaoke | [APK](https://github.com/nuvox-project/Nuvox-Android/releases/latest) |
| **Nuvox Tube** | `:app-tube` | `v1.1.0` | Android | Cliente de video con Media3, SponsorBlock, Shorts y multi-cuenta | [APK](https://github.com/nuvox-project/Nuvox-Tube/releases/tag/tube-v1.1.0) |
| **Nuvox Desktop** | `:desktop` | `v2.1.0` | Windows x64 | Cliente de escritorio nativo (Compose Multiplatform + libmpv) | [MSI](https://github.com/nuvox-project/Nuvox-Desktop/releases/tag/desktop-v2.1.0) |

---

## Novedades y por qué actualizar

Mantener Nuvox actualizado garantiza compatibilidad con los cambios de YouTube, mejor rendimiento y las últimas funciones:

### Nuvox Desktop `v2.1.0`
- **Barra superior oscura personalizada:** ventana nativa integrada con estética oscura uniforme.
- **Transmisiones en vivo (HLS/DASH) y pantalla completa:** corrección en vivos con reconexión automática y pantalla completa sin bordes.
- **Inicio y Shorts:** feed de Inicio actualizado y botón de recarga MD3 en Shorts.

### Nuvox Tube `v1.1.0`
- **Soporte multi-cuenta:** agregá, alterná y eliminá múltiples cuentas de YouTube con sesiones cifradas en tu dispositivo.
- **Feed de Shorts rediseñado:** mezcla inteligente entre tus suscripciones y descubrimiento, filtrando videos ya vistos y evitando creadores repetidos seguidos.
- **Por qué actualizar:** mejora la estabilidad de reproducción y resuelve bloqueos al cambiar de cuenta o cargar Shorts en cadena.

### Nuvox Desktop `v2.0.0`
- **Rediseño de Tube en 2 columnas:** incluye Modo Teatro, pantalla completa real, mini-reproductor y visor vertical de Shorts.
- **Mix Inteligente y Audiolibros:** mejor carga de listas y corrección en el empaquetado del instalador `.msi`.
- **Por qué actualizar:** reemplaza la arquitectura anterior por una interfaz mucho más rápida y estable en Windows.

### Nuvox Android `v3.0.8`
- **Corrección visual y de reproductor:** soluciona superposiciones del reproductor, mejora la carga de portadas en música local y limpia la vista de *Tu biblioteca*.

---

## Características principales

- **Sin anuncios y en segundo plano:** reproducción continua con pantalla apagada y controles nativos.
- **SponsorBlock integrado:** salta automáticamente patrocinios, intros y segmentos innecesarios.
- **Letras sincronizadas y karaoke:** ajuste manual de sincronización y traducción integrada.
- **Podcasts y Audiolibros:** rankings de Spotify Podcast Charts y seguimiento de progreso.
- **Descargas offline:** guardá contenido para escuchar sin conexión.

---

## Capturas de pantalla

### Nuvox Android & Nuvox Tube
![Nuvox Android y Nuvox Tube](docs/screenshots/android-showcase.png)

### Nuvox Desktop (Windows)
![Nuvox Desktop](docs/screenshots/desktop-tube.png)

---

## Privacidad y seguridad

- **Sin telemetría ni rastreo:** Nuvox no recopila estadísticas de uso ni envía datos a servidores propios.
- **Sesiones cifradas localmente:** las cookies de inicio de sesión se almacenan cifradas en el dispositivo y nunca salen de él.
- **Código abierto verificable:** podés auditar o compilar cada módulo directamente desde este repositorio.

---

## Descarga e instalación

La [**página oficial**](https://nuvox-project.github.io/Nuvox/) reúne las descargas de las tres aplicaciones. También podés elegir el instalador en **Assets** del canal que corresponda.

- [Nuvox Android](https://github.com/nuvox-project/Nuvox-Android/releases) · APK de música
- [Nuvox Tube](https://github.com/nuvox-project/Nuvox-Tube/releases) · APK de video
- [Nuvox Desktop](https://github.com/nuvox-project/Nuvox-Desktop/releases) · MSI para Windows x64

Si ya usás Nuvox, el cambio de canal no requiere reinstalar. Este repositorio conserva el código, el [historial anterior de publicaciones](https://github.com/nuvox-project/Nuvox/releases) y el [manifiesto de actualizaciones](version.json). Consultá la [guía de publicación](scripts/PUBLICACIONES.md) para preparar una nueva versión.

> En Android, habilitá *"Instalar aplicaciones desconocidas"* si tu navegador o gestor de archivos lo solicita.

---

## Preguntas frecuentes (FAQ)

- **¿Pierdo mis playlists o cuentas al actualizar?** No. Instalá el nuevo `.apk` o `.msi` encima de la versión anterior para conservar tus datos.
- **¿Por qué Windows o Android muestran una advertencia al instalar?** Porque son compilaciones independientes fuera de Play Store / Microsoft Store. Podés verificar los archivos directamente en Releases.
- **¿Necesito iniciar sesión para usar Nuvox?** No es obligatorio; podés usar la app sin cuenta o iniciar sesión para sincronizar tus suscripciones y biblioteca.

---

## Compilar desde el código fuente

**Requisitos:** JDK 17 y Android SDK (para los módulos Android).

    git clone https://github.com/nuvox-project/Nuvox.git
    cd Nuvox

    .\gradlew :app:assembleDebug
    .\gradlew :app-tube:assembleDebug

    .\desktop\prepare-windows-runtime.ps1
    .\gradlew :desktop:packageMsi --no-configuration-cache

Para reglas de arquitectura y flujo de trabajo, consultá [`AGENTS.md`](AGENTS.md). Si encontrás un error o querés proponer una mejora, abrí un [**Issue en GitHub**](https://github.com/nuvox-project/Nuvox/issues).

---

## Apoyar el proyecto

Nuvox es 100% gratuito y sin funciones pagas. Si te sirve y querés dar una mano voluntaria para mantener el desarrollo:

[![Apoyar en Cafecito](https://img.shields.io/badge/Apoyar-Cafecito-00A8E8?style=for-the-badge)](https://cafecito.app/nuvoxproject)
[![Support on Ko-fi](https://img.shields.io/badge/Support-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/nuvoxproject)

- **Argentina:** [Cafecito](https://cafecito.app/nuvoxproject)
- **Internacional:** [Ko-fi](https://ko-fi.com/nuvoxproject)

Dejar una ⭐ en el [repositorio](https://github.com/nuvox-project/Nuvox) también ayuda muchísimo a que más gente encuentre el proyecto.

---

## Créditos y agradecimientos

Nuvox es posible gracias al ecosistema de software libre. Agradecemos especialmente a los siguientes proyectos y comunidades:

- [**ReChord** (anteriormente BitChord)](https://github.com/kushagrasinghx/ReChord) (GPL-3.0) — inspiración arquitectónica y referencias de diseño para validación de contenedores en descargas, caché inteligente de audio en disco, letras multi-proveedor, crossfade superpuesto con doble reproductor, persistencia incremental de colas y recuperación de streams.
- [**NewPipeExtractor**](https://github.com/TeamNewPipe/NewPipeExtractor) — extracción de streams y metadatos públicos sin depender de servicios propietarios.
- [**AndroidX Media3 / ExoPlayer**](https://github.com/androidx/media) — motor de reproducción multimedia y sesiones en Android.
- [**LRCLIB**](https://lrclib.net/) y [**SimpMusic Lyrics**](https://simpmusic.org/) — catálogos abiertos y comunitarios de letras sincronizadas.
- [**SponsorBlock**](https://sponsor.ajay.app/) — base comunitaria para omitir segmentos patrocinados.
- [**Compose Multiplatform**](https://www.jetbrains.com/lp/compose-multiplatform/) y [**mpv / libmpv**](https://mpv.io/) — interfaz multiplataforma y motor nativo de reproducción en Nuvox Desktop.

---

## Aviso legal y licencia

Nuvox es un proyecto independiente de código abierto y **no está afiliado, patrocinado ni respaldado por Google, YouTube ni Spotify**. Distribuido bajo licencia [**GNU General Public License v3.0 (GPL-3.0)**](LICENSE).
