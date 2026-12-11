package com.akyz.downloader.data

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.akyz.downloader.core.DownloadOption
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.MediaInfo
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.core.Platform
import com.akyz.downloader.work.DownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
    private val storage: MediaStorage,
    private val settings: SettingsStore,
) {
    val items: Flow<List<DownloadItem>> = dao.observeAll()

    private val work get() = WorkManager.getInstance(context)

    suspend fun enqueue(info: MediaInfo, option: DownloadOption) {
        val id = dao.insert(
            DownloadItem(
                sourceUrl = option.url,
                pageUrl = info.pageUrl,
                title = if (info.options.size > 1) option.fileName.substringBeforeLast('.') else info.title,
                platform = info.platform.name,
                mediaType = option.type.name,
                qualityLabel = option.label,
                mimeType = option.mimeType,
                fileName = option.fileName,
                thumbnailUrl = info.thumbnailUrl,
                total = option.sizeBytes ?: -1,
            ),
        )
        schedule(id)
    }

    private suspend fun schedule(id: Long) {
        val wifiOnly = settings.settings.first().wifiOnly
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_ID to id))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .apply { if (!wifiOnly) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
            .build()
        work.enqueueUniqueWork(workName(id), ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun cancel(id: Long) {
        if (dao.cancel(id) > 0) {
            work.cancelUniqueWork(workName(id))
            FileTransfer.discard(storage.partialFile(id))
        }
    }

    suspend fun retry(id: Long) {
        dao.requeue(id)
        schedule(id)
    }

    /** Quita del historial sin borrar archivos ya descargados. */
    suspend fun removeFromHistory(item: DownloadItem) {
        if (item.status == DownloadStatus.COMPLETED) {
            dao.hide(item.id)
        } else {
            work.cancelUniqueWork(workName(item.id))
            FileTransfer.discard(storage.partialFile(item.id))
            dao.delete(item.id)
        }
    }

    suspend fun clearHistory() {
        dao.unsuccessfulIds().forEach {
            FileTransfer.discard(storage.partialFile(it))
            dao.delete(it)
        }
        dao.hideCompleted()
    }

    suspend fun deleteFile(item: DownloadItem): Boolean = withContext(Dispatchers.IO) {
        storage.delete(item).also { if (it) dao.delete(item.id) }
    }

    suspend fun rename(item: DownloadItem, title: String): Boolean = withContext(Dispatchers.IO) {
        val stored = storage.rename(item, title.trim()) ?: return@withContext false
        dao.rename(item.id, stored.name.substringBeforeLast('.'), stored.name, stored.path, stored.uri)
        true
    }

    suspend fun missingIds(items: List<DownloadItem>): Set<Long> = withContext(Dispatchers.IO) {
        items.filterNot { storage.exists(it) }.map { it.id }.toSet()
    }

    /** Copia a la biblioteca un archivo elegido por el usuario. */
    suspend fun import(uri: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val original = storage.displayName(uri) ?: "importado"
        val mime = resolver.getType(uri)?.takeIf { it.startsWith("video/") || it.startsWith("audio/") }
            ?: MediaFiles.mimeFor(original)
            ?: throw IOException("El archivo no es de vídeo ni de audio.")
        val name = if (MediaFiles.extension(original).isEmpty()) {
            MediaFiles.extensionFor(mime)?.let { "$original.$it" } ?: original
        } else {
            original
        }
        val stored = storage.save(
            source = { resolver.openInputStream(uri) ?: throw IOException("No se pudo leer el archivo.") },
            name = name,
            mime = mime,
            public = settings.settings.first().publicStorage,
        )
        val size = resolver.openFileDescriptor(Uri.parse(stored.uri), "r")?.use { it.statSize } ?: -1
        dao.insert(
            DownloadItem(
                sourceUrl = "",
                pageUrl = "",
                title = stored.name.substringBeforeLast('.'),
                platform = Platform.IMPORTED.name,
                mediaType = (if (mime.startsWith("audio/")) MediaType.AUDIO else MediaType.VIDEO).name,
                qualityLabel = "Original",
                mimeType = mime,
                fileName = stored.name,
                thumbnailUrl = null,
                status = DownloadStatus.COMPLETED,
                bytes = size,
                total = size,
                localUri = stored.uri,
                filePath = stored.path,
            ),
        )
    }

    private fun workName(id: Long) = "download-$id"
}
