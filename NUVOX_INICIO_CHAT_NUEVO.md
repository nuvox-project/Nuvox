# Nuvox: guía para continuar en un chat nuevo

## Contexto del proyecto

- Repositorio: `C:\Users\marco\Desktop\Proyecto_Android`
- Informe anterior adjunto: `C:\Users\marco\Downloads\output.md`
- Leer primero `AGENTS.md` y seguir las restricciones de `PROMPT 00`.
- No inspeccionar `SongClassifier.kt`, keystores, credenciales, sesiones, cookies ni archivos `.env`.
- No realizar operaciones Git remotas.

## Estado de la auditoría

- `output.md` contiene la revisión arquitectónica inicial y los informes de las fases 01–03.
- En la conversación anterior estaban disponibles las fases 08–14.
- Los informes completos de las fases 04–07 no estaban disponibles. No inventar sus resultados; recuperarlos si se necesitan para completar la auditoría.
- La FASE 15 fue exclusivamente de diagnóstico. No se modificó código ni se generaron archivos durante esa auditoría.
- La segunda revisión no confirmó ningún P0. Algunos P0 originales fueron falsos positivos o se degradaron a riesgos condicionados.
- El MSI no se pudo inspeccionar: no había un artefacto accesible para revisar sus metadatos y estructura.

## Hallazgos prioritarios depurados

1. **Android — descarga de video mal conectada.** La opción “Video + Audio (MP4)” en `LibraryScreen` llama al flujo de descarga de audio, que obtiene audio y guarda `.m4a`.
2. **Android — reintentos de descarga sin límite propio visible.** `MusicDownloadWorker` devuelve `Result.retry()` ante fallo de descarga o renombrado.
3. **Android — cookies de login al recrear la pantalla.** `LoginScreen` llama a `removeAllCookies` al desmontarse, incluso durante cambios de configuración.
4. **Android — reproducción, riesgos condicionados.** Revisar el arranque en frío, la restauración de `PlaybackQueue` tras su espera acotada, el futuro de `MediaController` y las claves de lista duplicadas. No se confirmaron como bloqueantes generales.
5. **Nuvox Tube — tráfico HTTP permitido.** El manifiesto declara `usesCleartextTraffic=true`; no se demostró que una solicitud concreta transmita credenciales en HTTP.
6. **Nuvox Tube — biblioteca compartida entre cuentas.** Los datos sincronizados se fusionan en preferencias comunes, sin partición visible por cuenta.
7. **Core — errores de sincronización ocultos.** `YouTubeAccountApi.syncAll` puede representar fallos parciales como listas vacías; Tube conserva datos anteriores cuando la lista está vacía, pero el estado puede quedar obsoleto.
8. **Core — recuperación destructiva de datos inválidos.** Algunas tiendas convierten JSON ilegible en lista vacía y pueden sobrescribir el dato al guardar.
9. **Android Shared — fallo de cifrado.** Si el cifrado devuelve `null`, escribir ese valor en preferencias puede eliminar la clave anterior.
10. **Desktop/MSI — evidencia insuficiente.** Falta el informe completo de fase 05 y no se revisó un MSI generado. No asumir compatibilidad ni defectos del instalador sin esa evidencia.

## Orden recomendado de trabajo

1. Corregir la acción Android de descarga MP4 para que use el flujo de video existente.
2. Definir reintentos limitados y estados finales claros para descargas.
3. Evitar que un cambio de configuración interrumpa el flujo legítimo de login.
4. Resolver los riesgos de inicialización, restauración de cola y conexión del controlador de reproducción.
5. Mejorar la propagación de errores y proteger los datos persistidos contra JSON inválido.
6. Definir y aplicar el modelo de aislamiento por cuenta de Tube; revisar HTTP, backup y registros.
7. Revisar el empaquetado MSI cuando haya un artefacto accesible y los informes de fase 04–07.
8. Abordar después las oportunidades de rendimiento, deuda técnica y pruebas de regresión.

## Prompt para iniciar el siguiente chat

```text
Continúa el trabajo de auditoría y reparación de Nuvox en:

C:\Users\marco\Desktop\Proyecto_Android

Antes de actuar, lee AGENTS.md y respeta PROMPT 00. No inspecciones
SongClassifier.kt ni archivos de credenciales, sesiones, cookies,
keystores o .env. No hagas operaciones Git remotas.

Informes disponibles:
- output.md contiene la revisión inicial y las fases 01–03.
- En el chat anterior estaban disponibles las fases 08–14.
- Los informes completos de las fases 04–07 no estaban disponibles.
  No inventes sus resultados.

Hallazgos prioritarios depurados:
1. Android: la opción “Video + Audio (MP4)” de LibraryScreen llama
   al flujo de descarga de audio. Empezar por verificar y corregir
   este problema de forma acotada.
2. Android: MusicDownloadWorker devuelve Result.retry() sin un límite
   propio visible.
3. Android: LoginScreen borra todas las cookies al desmontarse, también
   durante cambios de configuración.
4. Android: revisar arranque en frío, restauración de PlaybackQueue y
   fallos de MediaController; son riesgos condicionados, no P0.
5. Tube: el manifiesto permite tráfico HTTP y la biblioteca fusiona
   datos sincronizados de cuentas distintas en preferencias comunes.
6. Core: syncAll oculta fallos parciales como listas vacías; algunas
   tiendas pueden sobrescribir datos ilegibles al guardar.
7. Android Shared: si el cifrado devuelve null, la escritura puede
   eliminar el valor anterior.
8. Desktop/MSI: evidencia insuficiente; falta el informe completo de
   fase 05 y no se pudo revisar un MSI generado.

Orden recomendado: descarga de video, límites de reintento, ciclo de
login, riesgos de reproducción, persistencia y separación de cuentas,
y después empaquetado, rendimiento y pruebas.

Para la tarea actual, trabaja únicamente en el primer punto. Primero
inspecciona el flujo y confirma la causa; después implementa el cambio
mínimo y enumera los archivos modificados. No amplíes el alcance.
No ejecutes pruebas, compilaciones ni la aplicación salvo que te lo pida.
```

## Pendientes para el trabajo posterior

- Recuperar los informes completos de las fases 04–07.
- Corregir los problemas Android priorizados.
- Revisar el aislamiento de datos y la configuración de red/backup de Tube.
- Corregir la propagación de errores y la recuperación de datos en Core.
- Cuando exista un MSI, inspeccionar únicamente sus metadatos y estructura, respetando las restricciones originales.
- Validar las reparaciones con pruebas de aceptación acordadas.

## Restricciones de la auditoría anterior

La auditoría fue estática y de solo lectura. No se ejecutaron aplicaciones,
pruebas, compilaciones ni instaladores; tampoco se hicieron solicitudes
externas, operaciones Git remotas ni modificaciones de código. Este
documento es un resumen de traspaso y no valida en ejecución los hallazgos.
