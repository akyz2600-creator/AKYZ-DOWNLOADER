package com.akyz.downloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.data.DownloadItem
import com.akyz.downloader.data.DownloadStatus
import java.text.DateFormat
import java.util.Date

@Composable
fun DownloadsScreen(onPlay: (Long) -> Unit) {
    val model: DownloadsViewModel = viewModel(factory = ViewModels)
    val items by model.items.collectAsStateWithLifecycle()
    val active = items.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
    val history = items.filter { it !in active && !it.hidden }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Descargas") }
        item { Text("Activas", style = MaterialTheme.typography.titleMedium) }
        if (active.isEmpty()) {
            item { EmptyState(Icons.Rounded.CloudDownload, "No hay descargas en curso.") }
        }
        items(active, key = { it.id }) { item ->
            DownloadCard(item) {
                if (item.total > 0 && item.status == DownloadStatus.RUNNING) {
                    LinearProgressIndicator(
                        progress = { (item.bytes.toFloat() / item.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (item.status == DownloadStatus.RUNNING) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Text(statusText(item), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { model.cancel(item) }) { Text("Cancelar") }
            }
        }
        item { Text("Historial", style = MaterialTheme.typography.titleMedium) }
        if (history.isEmpty()) {
            item { Text("El historial está vacío.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(history, key = { it.id }) { item ->
            DownloadCard(item) {
                Text(
                    statusText(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (item.status == DownloadStatus.COMPLETED) {
                        TextButton(onClick = { onPlay(item.id) }) { Text("Reproducir") }
                    } else {
                        TextButton(onClick = { model.retry(item) }) { Text("Reintentar") }
                    }
                    TextButton(onClick = { model.remove(item) }) { Text("Quitar") }
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(item: DownloadItem, extra: @Composable () -> Unit) {
    GlowCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumbnail(item.thumbnailUrl, MediaType.valueOf(item.mediaType), Modifier.size(56.dp))
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        extra()
    }
}

private fun statusText(item: DownloadItem): String {
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(item.createdAt))
    val done = MediaFiles.formatBytes(item.bytes.coerceAtLeast(0))
    return when (item.status) {
        DownloadStatus.QUEUED -> item.error ?: "En cola, esperando red"
        DownloadStatus.RUNNING -> if (item.total > 0) {
            "${item.bytes * 100 / item.total} % · $done de ${MediaFiles.formatBytes(item.total)}"
        } else {
            "Descargando · $done"
        }
        DownloadStatus.COMPLETED -> "Completada · $done · $date"
        DownloadStatus.FAILED -> "Falló: ${item.error.orEmpty()}"
        DownloadStatus.CANCELLED -> "Cancelada · $date"
    }
}
