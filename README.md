# Akyz Downloader

App Android nativa (Kotlin + Jetpack Compose) para reconocer enlaces y descargar **contenido propio o autorizado**.

## Qué hace con cada enlace

| Fuente | Vista previa | Descarga |
|---|---|---|
| YouTube | Título, canal y miniatura (oEmbed oficial) | No. Abre YouTube, YouTube Studio o Takeout; importa tu archivo |
| TikTok | Lo que entregue oEmbed oficial (a veces solo el autor) | No. Abre TikTok; importa tu archivo |
| Internet Archive (`archive.org/details/…`) | Título, autor, licencia, miniatura | MP4 y audio disponibles, con selector de calidad |
| Enlace HTTPS directo a vídeo/audio | Nombre, servidor, tamaño | Archivo original |

No evade DRM, no extrae vídeos de plataformas y no elimina marcas de agua.

## Funciones

Pegado automático desde el portapapeles y "Compartir → Akyz Downloader" · descargas en segundo plano con
progreso, notificaciones, cancelar, reintentar y reanudar · historial · biblioteca con importar, renombrar,
compartir, abrir y eliminar · reproductor de vídeo y audio · galería o carpeta privada · solo Wi‑Fi.

## Instalar el APK

1. En el teléfono, descarga [AkyzDownloader-1.0.0-debug.apk](https://github.com/akyz2600-creator/AKYZ-DOWNLOADER/releases/download/v1.0.0/AkyzDownloader-1.0.0-debug.apk).
2. Abre el archivo descargado.
3. Autoriza "Instalar apps desconocidas" si Android lo pide.

Requiere Android 10 o superior. Si ya tienes instalada una compilación anterior, desinstálala primero
(ver [KNOWN_ISSUES.md](KNOWN_ISSUES.md)).

## Compilar

JDK 17 y Android SDK 35:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

APK en `app/build/outputs/apk/debug/`. También puedes abrir la carpeta con Android Studio.

Más información: [TECHNICAL_DOCS.md](TECHNICAL_DOCS.md) · [PROJECT_STATUS.md](PROJECT_STATUS.md)
