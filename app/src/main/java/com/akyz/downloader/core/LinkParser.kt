package com.akyz.downloader.core

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class Platform(val label: String) {
    YOUTUBE("YouTube"),
    TIKTOK("TikTok"),
    ARCHIVE("Internet Archive"),
    DIRECT("Archivo directo"),
    IMPORTED("Importado"),
}

sealed interface ParsedLink {
    data class Supported(
        val platform: Platform,
        val url: String,
        /** Id de vídeo (YouTube/TikTok) o de elemento (Internet Archive). */
        val id: String? = null,
    ) : ParsedLink

    data class Invalid(val reason: String) : ParsedLink
}

object LinkParser {
    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val bareRegex = Regex(
        """(?<![\w.@-])(?:www\.|m\.|vm\.|vt\.)?(?:youtube\.com|youtu\.be|tiktok\.com|archive\.org)/[^\s<>"]+""",
        RegexOption.IGNORE_CASE,
    )
    private val youtubeId = Regex("""[A-Za-z0-9_-]{11}""")
    private val mediaExtensions = setOf("mp4", "m4v", "webm", "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")

    /** Dominios de distribución de las plataformas: descargar de ellos sería extracción no autorizada. */
    private val platformCdns = listOf(
        "googlevideo.com", "youtube.com", "youtu.be", "youtube-nocookie.com",
        "tiktok.com", "tiktokcdn.com", "tiktokcdn-us.com", "tiktokcdn-eu.com",
        "tiktokv.com", "tiktokv.us", "byteoversea.com", "ibytedtos.com", "muscdn.com",
    )

    fun isPlatformHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        return platformCdns.any { h == it || h.endsWith(".$it") }
    }

    /** Extrae el primer enlace de un texto (portapapeles o "Compartir"). */
    fun extractUrl(text: String): String? {
        val found = urlRegex.find(text)?.value
            ?: bareRegex.find(text)?.value?.let { "https://$it" }
        return found?.trimEnd('.', ',', ';', ')', ']', '!', '?')
    }

    fun parse(text: String): ParsedLink {
        if (text.isBlank()) return ParsedLink.Invalid("Pega un enlace para continuar.")
        val raw = extractUrl(text.trim())
            ?: return ParsedLink.Invalid("No se encontró ningún enlace en el texto.")
        val url = raw.toHttpUrlOrNull()
            ?: return ParsedLink.Invalid("El enlace no es válido.")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return ParsedLink.Invalid("No se admiten enlaces con usuario o contraseña.")
        }
        val host = url.host.removePrefix("www.").removePrefix("m.")
        return when {
            host == "youtu.be" || host == "youtube.com" || host == "music.youtube.com" -> youtube(url, host)
            host == "tiktok.com" || host == "vm.tiktok.com" || host == "vt.tiktok.com" -> tiktok(url, host)
            isPlatformHost(url.host) -> ParsedLink.Invalid(
                "Ese es un enlace interno de la plataforma. Usa el enlace normal del vídeo.",
            )
            !url.isHttps -> ParsedLink.Invalid("Solo se admiten enlaces seguros (https://).")
            else -> other(url, host)
        }
    }

    private fun youtube(url: HttpUrl, host: String): ParsedLink {
        val segments = url.pathSegments
        val id = when {
            host == "youtu.be" -> segments.firstOrNull()
            segments.firstOrNull() == "watch" -> url.queryParameter("v")
            segments.firstOrNull() in setOf("shorts", "live", "embed") -> segments.getOrNull(1)
            else -> null
        }
        return if (id != null && youtubeId.matches(id)) {
            ParsedLink.Supported(Platform.YOUTUBE, "https://www.youtube.com/watch?v=$id", id)
        } else {
            ParsedLink.Invalid("El enlace de YouTube no apunta a un vídeo concreto.")
        }
    }

    private fun tiktok(url: HttpUrl, host: String): ParsedLink {
        val s = url.pathSegments.filter { it.isNotEmpty() }
        val secure = url.newBuilder().scheme("https").build().toString()
        // Enlaces cortos: se resuelven siguiendo la redirección oficial.
        if (host != "tiktok.com" && s.size == 1) return ParsedLink.Supported(Platform.TIKTOK, secure)
        if (s.size == 2 && s[0] == "t") return ParsedLink.Supported(Platform.TIKTOK, secure)
        if (s.size >= 3 && s[0].startsWith("@") && s[1] in setOf("video", "photo") && s[2].all { it.isDigit() }) {
            return ParsedLink.Supported(Platform.TIKTOK, "https://www.tiktok.com/${s[0]}/${s[1]}/${s[2]}", s[2])
        }
        return ParsedLink.Invalid("El enlace de TikTok no apunta a una publicación concreta.")
    }

    private fun other(url: HttpUrl, host: String): ParsedLink {
        val s = url.pathSegments.filter { it.isNotEmpty() }
        if (host == "archive.org" && s.size >= 2 && s[0] == "details") {
            return ParsedLink.Supported(Platform.ARCHIVE, url.toString(), s[1])
        }
        val extension = s.lastOrNull()?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (extension == "m3u8" || extension == "mpd") {
            return ParsedLink.Invalid("Las transmisiones (HLS/DASH) no se pueden descargar. Usa un enlace a un archivo.")
        }
        // Sin extensión conocida se comprueba el tipo de contenido con el servidor.
        return ParsedLink.Supported(Platform.DIRECT, url.toString())
    }

    fun isMediaExtension(extension: String) = extension.lowercase() in mediaExtensions
}
