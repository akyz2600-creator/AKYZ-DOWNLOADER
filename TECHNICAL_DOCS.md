# Documentación técnica

## Stack
Kotlin 2.0.21 · AGP 8.7.3 · Gradle 8.14.3 · Compose BOM 2024.12.01 · Material 3 · Navigation Compose · Room ·
WorkManager · DataStore · OkHttp · Media3 · Coil. `minSdk 29`, `targetSdk 35`. Versiones en `gradle/libs.versions.toml`.

## Estructura (MVVM, módulo único)
```
core/   LinkParser, modelos y utilidades (Kotlin puro)
data/   MediaResolver, FileTransfer, Network, Database, SettingsStore, MediaStorage, DownloadRepository
work/   DownloadWorker, Notifications, CancelReceiver
ui/     pantallas Compose y ViewModels
App.kt  contenedor de dependencias (sin framework de inyección)
```

## Flujo
`LinkParser` clasifica el enlace → `MediaResolver` obtiene datos (oEmbed, `archive.org/metadata`, o `HEAD`)
→ el usuario confirma sus derechos → `DownloadRepository` inserta en Room y programa `DownloadWorker`
→ `FileTransfer` escribe un `.part` → `MediaStorage` lo publica → estado `COMPLETED`.

## Garantías
- **Sin éxito simulado:** se rechazan HTML/JSON y archivos vacíos; si hay `Content-Length`, debe coincidir.
- **Reanudación:** `Range` + `If-Range` con `ETag`/`Last-Modified`. Hasta 3 reintentos en errores de red o 5xx.
- **Bloqueos:** solo HTTPS; los servidores de YouTube/TikTok se rechazan, también tras redirecciones.
- **Internet Archive:** se omiten elementos restringidos y archivos privados.

## Permisos
`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS` (opcional), `FOREGROUND_SERVICE(_DATA_SYNC)`.
Sin permisos de almacenamiento: MediaStore (Android 10+), carpeta privada con `FileProvider` e
importación con el selector del sistema.

## CI (`.github/workflows/android.yml`)
1. Pruebas unitarias, lint y APK debug.
2. Comprobación informativa contra YouTube, TikTok e Internet Archive (no bloquea).
3. Emuladores API 29 y 35: pruebas instrumentadas, instalación del APK, arranque y enlace compartido.
