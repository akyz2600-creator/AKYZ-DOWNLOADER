package com.akyz.downloader.ui

import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.ParsedLink

/** Android solo deja leer el portapapeles a la app que tiene el foco. */
private fun ClipboardManager.currentText(): String? = runCatching {
    primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
}.getOrNull()

@Composable
fun HomeScreen(onAnalyze: (String) -> Unit, onImport: () -> Unit) {
    val model: HomeViewModel = viewModel(factory = ViewModels)
    val text by model.text.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val focused = LocalWindowInfo.current.isWindowFocused

    LaunchedEffect(focused, settings?.autoPaste) {
        if (focused && settings?.autoPaste == true) clipboard.currentText()?.let(model::onClipboard)
    }

    val parsed = if (text.isBlank()) null else LinkParser.parse(text)
    val analyze = {
        if (parsed is ParsedLink.Supported) onAnalyze(parsed.url)
    }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "alpha",
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("Akyz Downloader", "Pega un enlace para reconocerlo")
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                .graphicsLayer { alpha = pulse }
                .background(AccentBrush),
        )

        GlowCard {
            OutlinedTextField(
                value = text,
                onValueChange = model::onText,
                label = { Text("Enlace") },
                placeholder = { Text("https://…") },
                modifier = Modifier.fillMaxWidth().testTag("link_field"),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { analyze() }),
                trailingIcon = {
                    if (text.isNotEmpty()) {
                        IconButton(onClick = { model.onText("") }) { Icon(Icons.Rounded.Close, "Borrar") }
                    }
                },
            )
            TextButton(
                onClick = {
                    val clip = clipboard.currentText()
                    if (clip.isNullOrBlank()) {
                        context.toast("El portapapeles está vacío.")
                    } else {
                        model.onText(LinkParser.extractUrl(clip) ?: clip)
                    }
                },
            ) {
                Icon(Icons.Rounded.ContentPaste, null)
                Text("Pegar del portapapeles", Modifier.padding(start = 8.dp))
            }
            AnimatedVisibility(parsed != null) {
                when (parsed) {
                    is ParsedLink.Supported -> Text("Reconocido: ${parsed.platform.label}", color = ElectricBlue)
                    is ParsedLink.Invalid -> Text(parsed.reason, color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
            }
            AccentButton(
                text = "Analizar enlace",
                onClick = analyze,
                enabled = parsed is ParsedLink.Supported,
                icon = Icons.Rounded.Search,
            )
        }

        GlowCard {
            Text("Qué se puede descargar", style = MaterialTheme.typography.titleMedium)
            Text("• Enlaces directos (https) a vídeo o audio que sea tuyo o tengas permiso de usar.")
            Text("• Páginas de archive.org con archivos abiertos.")
            Text("• YouTube y TikTok: vista previa y acceso a las opciones oficiales.")
            Row { TextButton(onClick = onImport) { Text("Importar un archivo propio") } }
        }
    }
}
