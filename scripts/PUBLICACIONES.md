# Publicar una versión de Nuvox

El código de las tres aplicaciones y la web permanecen en [Nuvox](https://github.com/nuvox-project/Nuvox). Cada aplicación tiene su propio repositorio público de distribución y su propia versión estable.

| Aplicación | Repositorio de distribución | Etiqueta | Bloque en `version.json` | Ruta de `releaseUrl` |
|---|---|---|---|---|
| Android | [Nuvox-Android](https://github.com/nuvox-project/Nuvox-Android/releases) | `vX.Y.Z` | `android` | `/releases/latest` |
| Tube | [Nuvox-Tube](https://github.com/nuvox-project/Nuvox-Tube/releases) | `tube-vX.Y.Z` | `nuvoxtube` | `/releases/tag/tube-vX.Y.Z` |
| Desktop | [Nuvox-Desktop](https://github.com/nuvox-project/Nuvox-Desktop/releases) | `desktop-vX.Y.Z` | `desktop` | `/releases/tag/desktop-vX.Y.Z` |

## Al publicar

1. Prepará únicamente la versión del producto que cambió. Conservá la identidad del paquete y la firma de actualización. En Android incrementá su `versionCode`. En Windows conservá el `upgradeUuid` del MSI.
2. Creá un borrador en el repositorio de distribución correspondiente. Adjuntá el APK firmado o el MSI, con un nombre sin espacios. En las notas incluí el enlace al código de esa compilación en `nuvox-project/Nuvox` usando su commit, la licencia y el SHA-256 del instalador. Los ZIP automáticos de los canales solo contienen la documentación de distribución.
3. Verificá el archivo y publicá la versión estable como **Latest** de ese canal. El script `Publish-NuvoxTube.ps1 -Upload` adjunta el APK a una publicación ya creada en `Nuvox-Tube`.
4. Editá solo el bloque correspondiente de [version.json](../version.json) en el repositorio principal. Actualizá `latestVersion` sin prefijo, `changelog`, `releaseUrl` según la tabla y `downloadUrl` con el enlace permanente del instalador en GitHub Releases. Actualizá la fila de la aplicación en el README.
5. Desde la raíz de Nuvox ejecutá `.\scripts\Test-NuvoxReleases.ps1` con GitHub CLI. Comprueba las etiquetas estables y los enlaces de los tres canales sin descargar los instaladores.
6. Publicá el manifiesto en `main` y comprobá los tres botones de la [web oficial](https://nuvox-project.github.io/Nuvox/) y la búsqueda de actualizaciones de cada app.

## Compatibilidad

Las instalaciones existentes consultan [el manifiesto central](https://raw.githubusercontent.com/nuvox-project/Nuvox/main/version.json). Conservá esa dirección y las claves actuales. Las apps abren `releaseUrl` y la web usa `downloadUrl` para descargar el archivo directamente. Si la web no puede leer el manifiesto, cada botón abre la última publicación estable de su repositorio.

Las publicaciones anteriores siguen en el [historial de Nuvox](https://github.com/nuvox-project/Nuvox/releases). Copiar un instalador sin cambios a otro canal no requiere incrementar su versión.
