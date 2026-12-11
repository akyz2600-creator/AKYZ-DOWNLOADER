package com.akyz.downloader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.core.Platform
import com.akyz.downloader.data.DownloadItem

@Composable
fun LibraryScreen(onPlay: (Long) -> Unit) {
    val model: LibraryViewModel = viewModel(factory = ViewModels)
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<DownloadItem?>(null) }
    var renaming by remember { mutableStateOf<DownloadItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.import(uri)
    }
    LaunchedEffect(model) { model.messages.collect { context.toast(it) } }

    val shown = state.items.filter { filter == null || it.mediaType == filter }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Biblioteca", "${state.items.size} archivos") }
        item {
            AccentButton("Importar archivo", { picker.launch(arrayOf("video/*", "audio/*")) }, icon = Icons.Rounded.Add)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(filter == null, { filter = null }, { Text("Todo") })
                MediaType.entries.forEach {
                    FilterChip(filter == it.name, { filter = it.name }, { Text(it.label) })
                }
            }
        }
        if (shown.isEmpty()) {
            item { EmptyState(Icons.Rounded.VideoLibrary, "Aquí aparecerán tus descargas e importaciones.") }
        }
        items(shown, key = { it.id }) { item ->
            val missing = item.id in state.missing
            GlowCard {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !missing) { onPlay(item.id) },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumbnail(item.thumbnailUrl, MediaType.valueOf(item.mediaType), Modifier.size(64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (missing) {
                                "Archivo no encontrado"
                            } else {
                                "${Platform.valueOf(item.platform).label} · " +
                                    MediaFiles.formatBytes(item.bytes.coerceAtLeast(0))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (missing) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    ItemMenu(
                        item = item,
                        missing = missing,
                        onPlay = { onPlay(item.id) },
                        onRename = { renaming = item },
                        onDelete = { deleting = item },
                    )
                }
            }
        }
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Eliminar archivo") },
            text = { Text("Se borrará \"${item.fileName}\" del teléfono.") },
            confirmButton = {
                TextButton(onClick = { model.delete(item); deleting = null }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
    renaming?.let { item ->
        var name by remember(item.id) { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Cambiar nombre") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = { model.rename(item, name); renaming = null },
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ItemMenu(
    item: DownloadItem,
    missing: Boolean,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, "Opciones") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            fun close(action: () -> Unit): () -> Unit = { open = false; action() }
            val uri = item.localUri
            if (!missing && uri != null) {
                DropdownMenuItem({ Text("Reproducir") }, close(onPlay))
                DropdownMenuItem({ Text("Compartir") }, close { context.shareFile(uri, item.mimeType, item.title) })
                DropdownMenuItem({ Text("Abrir con…") }, close { context.openFile(uri, item.mimeType) })
                DropdownMenuItem({ Text("Cambiar nombre") }, close(onRename))
            }
            if (item.pageUrl.isNotEmpty()) {
                DropdownMenuItem({ Text("Ver fuente") }, close { context.openUrl(item.pageUrl) })
            }
            DropdownMenuItem({ Text(if (missing) "Quitar de la biblioteca" else "Eliminar") }, close(onDelete))
        }
    }
}
