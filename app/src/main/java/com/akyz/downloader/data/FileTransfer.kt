package com.akyz.downloader.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class TransferException(message: String, val retryable: Boolean) : IOException(message)

data class TransferResult(val bytes: Long, val mimeType: String?)

/** Descarga por HTTP con reanudación. Solo informa éxito si el archivo llegó completo. */
class FileTransfer(private val client: OkHttpClient) {

    @OptIn(InternalCoroutinesApi::class)
    suspend fun download(
        url: String,
        target: File,
        onProgress: suspend (done: Long, total: Long) -> Unit,
    ): TransferResult = withContext(Dispatchers.IO) {
        val tagFile = tagFile(target)
        val tag = tagFile.takeIf { it.exists() }?.readText()
        val offset = if (tag != null) target.length() else 0L

        val request = Request.Builder().url(url)
            .header("User-Agent", MediaResolver.USER_AGENT)
            .header("Accept-Encoding", "identity")
        if (offset > 0 && tag != null) {
            request.header("Range", "bytes=$offset-").header("If-Range", tag)
        }

        val call = client.newCall(request.build())
        val onCancel = currentCoroutineContext()[Job]?.invokeOnCompletion(
            onCancelling = true,
        ) { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { response ->
                if (response.code == 416) {
                    discard(target)
                    throw TransferException("No se pudo reanudar; se empezará de nuevo.", retryable = true)
                }
                if (!response.isSuccessful) {
                    throw TransferException(
                        "El servidor respondió con el error ${response.code}.",
                        retryable = response.code >= 500 || response.code == 429,
                    )
                }
                val mime = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                if (mime != null && (mime.startsWith("text/") || mime == "application/json")) {
                    throw TransferException("El servidor devolvió una página, no un archivo multimedia.", false)
                }
                val append = response.code == 206 && offset > 0
                if (append && response.header("Content-Range")?.startsWith("bytes $offset-") != true) {
                    discard(target)
                    throw TransferException("El servidor envió un fragmento inesperado.", retryable = true)
                }
                val body = response.body ?: throw TransferException("El servidor no envió datos.", true)
                var done = if (append) offset else 0L
                val total = body.contentLength().let { if (it >= 0) it + done else -1L }
                if (total > 0 && total - done > (target.parentFile?.usableSpace ?: Long.MAX_VALUE)) {
                    throw TransferException("No hay espacio suficiente en el teléfono.", false)
                }

                val newTag = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                    ?: response.header("Last-Modified")
                if (!append) {
                    if (newTag != null) tagFile.writeText(newTag) else tagFile.delete()
                }

                body.byteStream().use { input ->
                    FileOutputStream(target, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            onProgress(done, total)
                        }
                    }
                }
                if (done == 0L) throw TransferException("El archivo llegó vacío.", false)
                if (total > 0 && done != total) {
                    throw TransferException("La descarga quedó incompleta.", retryable = true)
                }
                tagFile.delete()
                TransferResult(done, mime)
            }
        } catch (e: TransferException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlockedHostException) {
            throw TransferException(e.message.orEmpty(), retryable = false)
        } catch (e: IOException) {
            ensureActive()
            throw TransferException("Se interrumpió la conexión.", retryable = true)
        } finally {
            onCancel?.dispose()
        }
    }

    companion object {
        private fun tagFile(target: File) = File(target.path + ".tag")

        fun discard(target: File) {
            target.delete()
            tagFile(target).delete()
        }
    }
}
