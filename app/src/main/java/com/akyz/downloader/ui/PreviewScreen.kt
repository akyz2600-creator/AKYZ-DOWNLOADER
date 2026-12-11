package com.akyz.downloader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akyz.downloader.core.MediaFiles
import com.akyz.downloader.core.MediaInfo
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.core.Platform

@Composable
fun PreviewScreen(onBack: () -> Unit, onQueued: () -> Unit, onImport: () -> Unit) {
    val model: PreviewViewModel = viewModel(factory = ViewModels)
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
            ScreenTitle("Vista previa")
        }
        when (val current = state) {
            PreviewState.Loading -> Column(
                Modifier.fillMaxWidth().padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Text("Analizando…", Modifier.padding(top = 16.dp))
            }
            is PreviewState.Error -> GlowCard {
                Text(current.message, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = model::load) { Text("Reintentar") }
                model.link?.let { link ->
                    OutlinedButton(onClick = { context.openUrl(link.url) }) {
                        Text("Abrir en ${link.platform.label}")
                    }
                }
                OutlinedButton(onClick = onImport) { Text("Importar un archivo propio") }
            }
            is PreviewState.Ready -> Content(current, model, onQueued, onImport)
        }
    }
}

@Composable
private fun Content(state: PreviewState.Ready, model: PreviewViewModel, onQueued: () -> Unit, onImport: () -> Unit) {
    val info = state.info
    val context = LocalContext.current
    val types = MediaType.entries.filter { type -> info.options.any { it.type == type } }

    GlowCard {
        Thumbnail(
            info.thumbnailUrl,
            types.firstOrNull() ?: MediaType.VIDEO,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        )
        Text(info.title, style = MaterialTheme.typography.titleLarge)
        InfoRow("Plataforma", info.platform.label)
        info.author?.let { InfoRow(if (info.platform == Platform.DIRECT) "Servidor" else "Autor", it) }
        info.durationSeconds?.let { InfoRow("Duración", MediaFiles.formatDuration(it)) }
        info.license?.let { InfoRow("Licencia", it) }
    }

    if (info.options.isEmpty()) {
        Alternatives(info, onImport)
        return
    }

    var typeName by rememberSaveable { mutableStateOf(types.first().name) }
    val type = MediaType.valueOf(typeName)
    val options = info.options.filter { it.type == type }
    // Las opciones llegan ordenadas de mayor a menor calidad.
    var selected by rememberSaveable(typeName) {
        mutableStateOf(if (state.preferHighest) 0 else options.lastIndex)
    }
    var confirmed by rememberSaveable { mutableStateOf(false) }

    val start = {
        model.download(info, options[selected.coerceIn(options.indices)], onQueued)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.toast("Sin permiso de notificaciones: sigue el progreso en Descargas.")
        start()
    }

    GlowCard {
        Text("Formato", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MediaType.entries.forEach {
                FilterChip(
                    selected = it == type,
                    enabled = it in types,
                    onClick = { typeName = it.name },
                    label = { Text(it.label) },
                )
            }
        }
        if (MediaType.AUDIO !in types) {
            Text(
                "La fuente no ofrece un archivo de audio aparte.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Calidad disponible", style = MaterialTheme.typography.titleMedium)
        options.forEachIndexed { index, option ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = index == selected, onClick = { selected = index }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = index == selected, onClick = null, modifier = Modifier.padding(8.dp))
                Column {
                    Text(option.label)
                    Text(
                        option.sizeBytes?.let(MediaFiles::formatBytes) ?: "Tamaño desconocido",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().toggleable(value = confirmed, onValueChange = { confirmed = it }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = confirmed, onCheckedChange = null, modifier = Modifier.padding(8.dp))
        Text("El contenido es mío, tiene una licencia que lo permite o cuento con autorización.")
    }
    AccentButton(
        text = "Descargar",
        enabled = confirmed,
        onClick = {
            val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
        },
    )
}

@Composable
private fun Alternatives(info: MediaInfo, onImport: () -> Unit) {
    val context = LocalContext.current
    GlowCard {
        Text("Descarga no disponible", style = MaterialTheme.typography.titleMedium)
        info.notice?.let { Text(it) }
        AccentButton(
            text = "Abrir en ${info.platform.label}",
            onClick = { context.openUrl(info.pageUrl) },
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
        )
        when (info.platform) {
            Platform.YOUTUBE -> {
                OutlinedButton(onClick = { context.openUrl("https://studio.youtube.com") }) {
                    Text("Mis vídeos en YouTube Studio")
                }
                OutlinedButton(onClick = { context.openUrl("https://takeout.google.com") }) {
                    Text("Exportar mis datos (Google Takeout)")
                }
            }
            Platform.TIKTOK -> OutlinedButton(onClick = { context.openUrl("https://support.tiktok.com") }) {
                Text("Ayuda oficial de TikTok")
            }
            else -> Unit
        }
        OutlinedButton(onClick = onImport) { Text("Importar mi archivo") }
    }
}
