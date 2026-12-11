package com.akyz.downloader.ui

import android.content.Intent
import android.os.StatFs
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akyz.downloader.BuildConfig
import com.akyz.downloader.core.MediaFiles

@Composable
fun SettingsScreen() {
    val model: SettingsViewModel = viewModel(factory = ViewModels)
    val settings by model.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    val free = remember { StatFs(context.filesDir.path).availableBytes }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("Ajustes")
        GlowCard {
            Text("Almacenamiento", style = MaterialTheme.typography.titleMedium)
            Toggle(
                "Guardar en la galería",
                if (settings.publicStorage) {
                    "Movies/AkyzDownloader y Music/AkyzDownloader"
                } else {
                    "Carpeta privada: se borra al desinstalar la app"
                },
                settings.publicStorage,
            ) { model.update(settings.copy(publicStorage = it)) }
            InfoRow("Espacio libre", MediaFiles.formatBytes(free))
        }
        GlowCard {
            Text("Preferencias", style = MaterialTheme.typography.titleMedium)
            Toggle("Pegar automáticamente", "Detectar enlaces del portapapeles al abrir", settings.autoPaste) {
                model.update(settings.copy(autoPaste = it))
            }
            Toggle("Solo con Wi‑Fi", "Se aplica a las descargas nuevas y reintentos", settings.wifiOnly) {
                model.update(settings.copy(wifiOnly = it))
            }
            Toggle("Preferir máxima calidad", "Opción preseleccionada en la vista previa", settings.preferHighest) {
                model.update(settings.copy(preferHighest = it))
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
            ) { Text("Notificaciones") }
            OutlinedButton(onClick = { confirmClear = true }) { Text("Borrar historial") }
        }
        GlowCard {
            Text("Uso responsable", style = MaterialTheme.typography.titleMedium)
            Text(
                "Descarga solo contenido propio o autorizado. La app no evade DRM, no extrae vídeos de " +
                    "YouTube ni TikTok y no elimina marcas de agua. Sin publicidad ni seguimiento.",
            )
            InfoRow("Versión", BuildConfig.VERSION_NAME)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Borrar historial") },
            text = { Text("Los archivos descargados se conservan en la Biblioteca.") },
            confirmButton = {
                TextButton(onClick = { model.clearHistory(); confirmClear = false }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
