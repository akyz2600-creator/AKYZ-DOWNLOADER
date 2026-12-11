package com.akyz.downloader.work

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.akyz.downloader.App
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.data.DownloadItem
import com.akyz.downloader.data.DownloadStatus
import com.akyz.downloader.data.FileTransfer
import com.akyz.downloader.data.TransferException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app get() = applicationContext as App
    private val id get() = inputData.getLong(KEY_ID, -1)

    override suspend fun doWork(): Result {
        val dao = app.database.downloads()
        val item = dao.get(id) ?: return Result.success()
        if (item.status == DownloadStatus.CANCELLED || item.status == DownloadStatus.COMPLETED) {
            return Result.success()
        }
        val partial = app.storage.partialFile(id)
        return try {
            dao.setStatus(id, DownloadStatus.RUNNING)
            showProgress(item, item.bytes, item.total)

            var lastUpdate = 0L
            val result = FileTransfer(app.fileClient).download(item.sourceUrl, partial) { done, total ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastUpdate >= 600 || done == total) {
                    lastUpdate = now
                    dao.setProgress(id, done, total)
                    showProgress(item, done, total)
                }
            }

            val mime = result.mimeType?.takeIf { it.startsWith("video/") || it.startsWith("audio/") }
                ?: MediaFiles.mimeFor(item.fileName)
                ?: item.mimeType
            val stored = app.storage.save(
                source = { partial.inputStream() },
                name = item.fileName,
                mime = mime,
                public = app.settings.settings.first().publicStorage,
            )
            val updated = dao.complete(id, stored.uri, stored.path, result.bytes, mime)
            FileTransfer.discard(partial)
            if (updated == 0) {
                // Se canceló justo al terminar: no dejar un archivo huérfano.
                app.storage.delete(item.copy(localUri = stored.uri, filePath = stored.path))
            } else {
                Notifications.result(applicationContext, id, item.title, null)
            }
            Result.success()
        } catch (e: CancellationException) {
            // El sistema detuvo el trabajo; si no fue el usuario, vuelve a la cola.
            withContext(NonCancellable) { dao.setStatus(id, DownloadStatus.QUEUED) }
            throw e
        } catch (e: TransferException) {
            if (e.retryable && runAttemptCount < MAX_RETRIES) {
                dao.setStatus(id, DownloadStatus.QUEUED, "${e.message} Se reintentará.")
                Result.retry()
            } else {
                fail(item, e.message ?: "Error desconocido.")
            }
        } catch (e: Exception) {
            fail(item, e.message ?: "No se pudo guardar el archivo.")
        }
    }

    private suspend fun fail(item: DownloadItem, message: String): Result {
        app.database.downloads().setStatus(item.id, DownloadStatus.FAILED, message)
        Notifications.result(applicationContext, item.id, item.title, message)
        return Result.failure()
    }

    private fun foregroundInfo(title: String, done: Long, total: Long): ForegroundInfo {
        val cancel = PendingIntent.getBroadcast(
            applicationContext,
            id.toInt(),
            Intent(applicationContext, CancelReceiver::class.java).putExtra(KEY_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return ForegroundInfo(
            id.toInt() + 1,
            Notifications.progress(applicationContext, title, done, total, cancel),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private suspend fun showProgress(item: DownloadItem, done: Long, total: Long) {
        try {
            setForeground(foregroundInfo(item.title, done, total))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Android puede negar el primer plano si la app está en segundo plano; la descarga continúa.
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo("Descarga", 0, -1)

    companion object {
        const val KEY_ID = "download_id"
        private const val MAX_RETRIES = 3
    }
}
