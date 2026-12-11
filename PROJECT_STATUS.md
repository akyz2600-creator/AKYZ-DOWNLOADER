# Estado del proyecto

**Versión 1.0.0 — implementada, compilada y probada en emulador (10‑12‑2026).**

Resultado verificado: [ejecución de CI 48687414798](https://github.com/akyz2600-creator/AKYZ-DOWNLOADER/actions/runs/48687414798), commit `4288756`.

| Comprobación | Resultado |
|---|---|
| Compilación y APK debug (artefacto `AkyzDownloader-debug-apk`) | Correcto |
| 18 pruebas unitarias y lint | Correcto |
| YouTube e Internet Archive reales | Responden con datos |
| TikTok real | Solo reproductor y usuario (sin título ni miniatura) |
| Emulador Android 10 (API 29) y 15 (API 35) | 4 pruebas instrumentadas, instalación y arranque correctos |

Las pruebas instrumentadas cubren: navegación por las pantallas, guardar/renombrar/borrar en galería y
carpeta privada, descarga real por Internet, y el recorrido analizar → descargar → reproducir.

## Pendiente
- Probar en un teléfono físico y revisar el diseño en pantalla (no se han revisado capturas).
- Firma de lanzamiento si se va a distribuir.

Limitaciones: [KNOWN_ISSUES.md](KNOWN_ISSUES.md).
