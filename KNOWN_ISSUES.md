# Limitaciones conocidas

## Por diseño o por las plataformas
- YouTube y TikTok no se descargan: no ofrecen una vía autorizada para apps de terceros.
- TikTok oEmbed puede responder solo con el reproductor (sin título ni miniatura). Observado el 10‑12‑2026
  desde el servidor de compilación.
- El audio solo se ofrece si la fuente publica un archivo de audio; no se extrae de un vídeo.
- No se admiten HLS/DASH ni enlaces `http://`.

## Pendiente o mejorable
- Cada compilación de CI firma con una clave debug distinta: hay que desinstalar antes de instalar otra.
  Al desinstalar se pierden historial y carpeta privada; los archivos de la galería se conservan en el
  teléfono, pero la nueva instalación no los lista (se pueden importar, lo que crea una copia).
- Para publicar en una tienda falta una firma de lanzamiento y revisar sus políticas.
- El audio se pausa al salir de la app (no hay reproducción en segundo plano).
- Solo en español; los textos están en el código.
- Android 15 limita a 6 h al día el trabajo en primer plano de tipo `dataSync`.
- "Solo con Wi‑Fi" no cambia las descargas que ya están en cola.

## Sin probar en un teléfono físico
El diseño no se ha revisado visualmente. No tienen prueba automática las notificaciones, compartir, el
selector de importación, cancelar o reintentar desde la interfaz ni el pegado automático.
