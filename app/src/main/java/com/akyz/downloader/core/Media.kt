package com.akyz.downloader.core

enum class MediaType(val label: String) { VIDEO("Vídeo"), AUDIO("Audio") }

data class DownloadOption(
    val url: String,
    val type: MediaType,
    val label: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val height: Int? = null,
)

data class MediaInfo(
    val platform: Platform,
    val pageUrl: String,
    val title: String,
    val author: String? = null,
    val thumbnailUrl: String? = null,
    val license: String? = null,
    val durationSeconds: Long? = null,
    val options: List<DownloadOption> = emptyList(),
    /** Explicación cuando no hay opciones de descarga. */
    val notice: String? = null,
)

object MediaFiles {
    private val mimeByExtension = mapOf(
        "mp4" to "video/mp4", "m4v" to "video/mp4", "webm" to "video/webm",
        "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac",
        "ogg" to "audio/ogg", "opus" to "audio/ogg", "flac" to "audio/flac", "wav" to "audio/x-wav",
    )

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun mimeFor(name: String): String? = mimeByExtension[extension(name)]

    fun extensionFor(mime: String): String? = when (mime.lowercase()) {
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/aac" -> "aac"
        "audio/ogg" -> "ogg"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/wav", "audio/x-wav" -> "wav"
        else -> null
    }

    fun safeFileName(name: String): String {
        val cleaned = name.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").trim().trimStart('.')
        if (cleaned.isEmpty()) return "archivo"
        if (cleaned.length <= 120) return cleaned
        val ext = extension(cleaned)
        return if (ext.isNotEmpty() && ext.length <= 5) {
            cleaned.take(119 - ext.length) + "." + ext
        } else {
            cleaned.take(120)
        }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    }

    fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
