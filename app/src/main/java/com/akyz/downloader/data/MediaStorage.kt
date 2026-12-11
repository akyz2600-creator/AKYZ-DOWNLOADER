package com.akyz.downloader.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.akyz.downloader.core.MediaFiles
import java.io.File
import java.io.IOException

data class StoredFile(val uri: String, val path: String?, val name: String)

/** Galería (MediaStore, sin permisos desde Android 10) o carpeta privada de la app. */
class MediaStorage(private val context: Context) {

    private val resolver get() = context.contentResolver

    fun partialFile(id: Long): File =
        File(context.filesDir, "partial").apply { mkdirs() }.resolve("$id.part")

    private fun privateDir(): File =
        (context.getExternalFilesDir("media") ?: File(context.filesDir, "media")).apply { mkdirs() }

    private fun uniqueFile(dir: File, name: String): File {
        var file = File(dir, name)
        val base = name.substringBeforeLast('.')
        val ext = MediaFiles.extension(name).let { if (it.isEmpty()) "" else ".$it" }
        var n = 1
        while (file.exists()) file = File(dir, "$base (${n++})$ext")
        return file
    }

    private fun fileUri(file: File): String =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file).toString()

    fun save(source: () -> java.io.InputStream, name: String, mime: String, public: Boolean): StoredFile {
        val safe = MediaFiles.safeFileName(name)
        if (!public) {
            val file = uniqueFile(privateDir(), safe)
            try {
                source().use { input -> file.outputStream().use { input.copyTo(it) } }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            return StoredFile(fileUri(file), file.absolutePath, file.name)
        }

        val audio = mime.startsWith("audio/")
        val collection = if (audio) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val folder = if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safe)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("No se pudo crear el archivo.")
        try {
            source().use { input ->
                (resolver.openOutputStream(uri) ?: throw IOException("No se pudo escribir el archivo."))
                    .use { input.copyTo(it) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return StoredFile(uri.toString(), null, displayName(uri) ?: safe)
    }

    fun displayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    fun exists(item: DownloadItem): Boolean {
        item.filePath?.let { return File(it).exists() }
        val uri = item.localUri ?: return false
        return runCatching {
            resolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    /** Devuelve false si Android no permite borrar el archivo. */
    fun delete(item: DownloadItem): Boolean {
        item.filePath?.let { return File(it).let { f -> !f.exists() || f.delete() } }
        val uri = item.localUri ?: return true
        return runCatching { resolver.delete(Uri.parse(uri), null, null) > 0 || !exists(item) }
            .getOrDefault(false)
    }

    fun rename(item: DownloadItem, newTitle: String): StoredFile? {
        val ext = MediaFiles.extension(item.fileName)
        val name = MediaFiles.safeFileName(if (ext.isEmpty()) newTitle else "$newTitle.$ext")
        item.filePath?.let { path ->
            val old = File(path)
            val target = uniqueFile(old.parentFile ?: return null, name)
            return if (old.renameTo(target)) StoredFile(fileUri(target), target.absolutePath, target.name) else null
        }
        val uri = Uri.parse(item.localUri ?: return null)
        return runCatching {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }
            if (resolver.update(uri, values, null, null) > 0) {
                StoredFile(uri.toString(), null, displayName(uri) ?: name)
            } else {
                null
            }
        }.getOrNull()
    }

    companion object {
        const val FOLDER = "AkyzDownloader"
    }
}
