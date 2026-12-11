package com.akyz.downloader.data

import com.akyz.downloader.core.DownloadOption
import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.MediaInfo
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.core.ParsedLink
import com.akyz.downloader.core.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

class ResolveException(message: String) : Exception(message)

/** Obtiene los datos de un enlace usando solo servicios públicos oficiales (oEmbed, API de metadatos). */
class MediaResolver(
    private val client: OkHttpClient,
    private val fileClient: OkHttpClient,
) {

    suspend fun resolve(link: ParsedLink.Supported): MediaInfo = runInterruptible(Dispatchers.IO) {
        try {
            when (link.platform) {
                Platform.YOUTUBE -> youtube(link)
                Platform.TIKTOK -> tiktok(link)
                Platform.ARCHIVE -> archive(link)
                Platform.DIRECT -> direct(link)
                Platform.IMPORTED -> throw ResolveException("Enlace no admitido.")
            }
        } catch (e: ResolveException) {
            throw e
        } catch (e: BlockedHostException) {
            throw ResolveException(e.message.orEmpty())
        } catch (e: JSONException) {
            throw ResolveException("El servidor respondió con datos que no se pudieron leer.")
        } catch (e: IOException) {
            throw ResolveException("No se pudo conectar. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    private fun get(url: HttpUrl): Response =
        client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute()

    private fun json(url: HttpUrl, notFound: String): JSONObject = get(url).use { response ->
        if (response.code in setOf(400, 401, 403, 404)) throw ResolveException(notFound)
        if (!response.isSuccessful) throw ResolveException("El servidor respondió con el error ${response.code}.")
        JSONObject(response.body!!.string())
    }

    private fun oembed(endpoint: String, videoUrl: String, platform: Platform): MediaInfo {
        val url = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("url", videoUrl)
            .addQueryParameter("format", "json")
            .build()
        val data = json(url, "El vídeo no existe, es privado o no permite ver sus datos.")
        return parseOembed(data, videoUrl, platform)
    }

    private fun youtube(link: ParsedLink.Supported) =
        oembed("https://www.youtube.com/oembed", link.url, Platform.YOUTUBE)

    private fun tiktok(link: ParsedLink.Supported): MediaInfo {
        var videoUrl = link.url
        if (link.id == null) {
            videoUrl = get(videoUrl.toHttpUrl()).use { it.request.url }.let { final ->
                val parsed = LinkParser.parse(final.toString())
                (parsed as? ParsedLink.Supported)?.takeIf { it.id != null }?.url
                    ?: throw ResolveException("No se pudo resolver el enlace corto. Copia el enlace completo.")
            }
        }
        return oembed("https://www.tiktok.com/oembed", videoUrl, Platform.TIKTOK)
    }

    private fun archive(link: ParsedLink.Supported): MediaInfo {
        val id = link.id!!
        val url = "https://archive.org/metadata".toHttpUrl().newBuilder().addPathSegment(id).build()
        val data = json(url, "El elemento no existe en Internet Archive.")
        return parseArchive(id, link.url, data)
    }

    private fun direct(link: ParsedLink.Supported): MediaInfo {
        val request = Request.Builder().url(link.url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
        var response = fileClient.newCall(request.head().build()).execute()
        if (response.code == 405 || response.code == 501) {
            response.close()
            response = fileClient.newCall(request.get().header("Range", "bytes=0-0").build()).execute()
        }
        return response.use {
            if (!it.isSuccessful) {
                throw ResolveException(
                    if (it.code == 401 || it.code == 403) "El servidor no permite acceder a este archivo."
                    else "El servidor respondió con el error ${it.code}.",
                )
            }
            val size = if (it.code == 206) {
                it.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
            } else {
                it.header("Content-Length")?.toLongOrNull()
            }
            directInfo(
                pageUrl = link.url,
                finalUrl = it.request.url,
                contentType = it.header("Content-Type"),
                disposition = it.header("Content-Disposition"),
                size = size,
            )
        }
    }

    companion object {
        const val USER_AGENT = "AkyzDownloader/1.0 (Android)"

        const val YOUTUBE_NOTICE =
            "YouTube no permite que otras apps descarguen sus vídeos. Puedes verlo o guardarlo sin conexión " +
                "en la app oficial. Si el vídeo es tuyo, bájalo desde YouTube Studio e impórtalo aquí."
        const val TIKTOK_NOTICE =
            "TikTok no ofrece una API para descargar vídeos. Si el autor lo permite, usa \"Guardar vídeo\" en " +
                "la app oficial. Si es tuyo, impórtalo aquí desde tu galería."

        private val videoExtensions = setOf("mp4", "m4v")
        private val audioExtensions = setOf("mp3", "m4a", "ogg", "flac", "wav")

        private fun JSONObject.text(key: String): String? {
            val value = when (val v = opt(key)) {
                is JSONArray -> (0 until v.length()).joinToString(", ") { v.optString(it) }
                null, JSONObject.NULL -> ""
                else -> v.toString()
            }
            return value.trim().ifEmpty { null }
        }

        fun parseOembed(data: JSONObject, videoUrl: String, platform: Platform): MediaInfo {
            val title = data.text("title")
            // TikTok a veces responde solo con el reproductor: el usuario sale del propio enlace.
            val handle = Regex("""tiktok\.com/(@[^/?]+)""").find(videoUrl)?.groupValues?.get(1)
            val author = data.text("author_name") ?: handle?.takeIf { data.text("embed_product_id") != null }
            val thumbnail = data.text("thumbnail_url")
            // Algunas respuestas de error llegan con código 200 y sin ningún dato del vídeo.
            if (title == null && author == null && thumbnail == null) {
                throw ResolveException("${platform.label} no entregó datos de esta publicación.")
            }
            return MediaInfo(
                platform = platform,
                pageUrl = videoUrl,
                title = title ?: "Publicación de ${author ?: platform.label}",
                author = author,
                thumbnailUrl = thumbnail,
                notice = when {
                    platform == Platform.YOUTUBE -> YOUTUBE_NOTICE
                    title == null -> "TikTok no entregó título ni miniatura. $TIKTOK_NOTICE"
                    else -> TIKTOK_NOTICE
                },
            )
        }

        fun parseArchive(id: String, pageUrl: String, data: JSONObject): MediaInfo {
            val metadata = data.optJSONObject("metadata")
                ?: throw ResolveException("El elemento no existe en Internet Archive.")
            val restricted = data.optBoolean("is_dark") || metadata.text("access-restricted-item") == "true"
            val files = data.optJSONArray("files") ?: JSONArray()
            val options = if (restricted) emptyList() else (0 until files.length()).mapNotNull { i ->
                val file = files.optJSONObject(i) ?: return@mapNotNull null
                val name = file.text("name") ?: return@mapNotNull null
                if (file.text("private") == "true") return@mapNotNull null
                val ext = MediaFiles.extension(name)
                val type = when (ext) {
                    in videoExtensions -> MediaType.VIDEO
                    in audioExtensions -> MediaType.AUDIO
                    else -> return@mapNotNull null
                }
                val height = file.text("height")?.toIntOrNull()?.takeIf { it > 0 }
                val quality = if (type == MediaType.VIDEO && height != null) "${height}p" else ext.uppercase()
                val shortName = name.substringAfterLast('/')
                DownloadOption(
                    url = "https://archive.org/download".toHttpUrl().newBuilder()
                        .addPathSegment(id)
                        .apply { name.split('/').forEach { addPathSegment(it) } }
                        .build().toString(),
                    type = type,
                    label = "$quality · $shortName",
                    fileName = MediaFiles.safeFileName(shortName),
                    mimeType = MediaFiles.mimeFor(name)!!,
                    sizeBytes = file.text("size")?.toLongOrNull(),
                    height = height,
                )
            }.sortedWith(compareByDescending<DownloadOption> { it.height ?: 0 }.thenByDescending { it.sizeBytes ?: 0 })

            return MediaInfo(
                platform = Platform.ARCHIVE,
                pageUrl = pageUrl,
                title = metadata.text("title") ?: id,
                author = metadata.text("creator"),
                thumbnailUrl = "https://archive.org/services/img/$id",
                license = metadata.text("licenseurl") ?: metadata.text("rights"),
                options = options,
                notice = when {
                    restricted -> "Este elemento tiene el acceso restringido y no se puede descargar."
                    options.isEmpty() -> "Este elemento no ofrece archivos de vídeo MP4 ni de audio."
                    else -> null
                },
            )
        }

        fun directInfo(
            pageUrl: String,
            finalUrl: HttpUrl,
            contentType: String?,
            disposition: String?,
            size: Long?,
        ): MediaInfo {
            val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val suggested = disposition
                ?.let { Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            var name = suggested ?: finalUrl.pathSegments.lastOrNull { it.isNotEmpty() } ?: "archivo"
            val known = MediaFiles.mimeFor(name)
            val finalMime = when {
                mime.startsWith("video/") || mime.startsWith("audio/") -> mime
                (mime.isEmpty() || mime == "application/octet-stream" || mime == "binary/octet-stream") &&
                    known != null -> known
                else -> throw ResolveException(
                    "El enlace no apunta a un archivo de vídeo o audio. " +
                        "Usa un enlace directo al archivo o una página de archive.org.",
                )
            }
            if (finalMime.contains("mpegurl") || finalMime.contains("dash")) {
                throw ResolveException("Las transmisiones (HLS/DASH) no se pueden descargar.")
            }
            if (known == null) MediaFiles.extensionFor(finalMime)?.let { name = "$name.$it" }
            val type = if (finalMime.startsWith("audio/")) MediaType.AUDIO else MediaType.VIDEO
            val safe = MediaFiles.safeFileName(name)
            return MediaInfo(
                platform = Platform.DIRECT,
                pageUrl = pageUrl,
                title = safe.substringBeforeLast('.'),
                author = finalUrl.host,
                options = listOf(
                    DownloadOption(
                        url = pageUrl,
                        type = type,
                        label = "Original · ${MediaFiles.extension(safe).uppercase().ifEmpty { finalMime }}",
                        fileName = safe,
                        mimeType = finalMime,
                        sizeBytes = size?.takeIf { it > 0 },
                    ),
                ),
            )
        }
    }
}
