package com.akyz.downloader.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.akyz.downloader.App
import com.akyz.downloader.core.MediaType
import com.akyz.downloader.data.DownloadItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** El reproductor vive en el ViewModel para conservar la posición al girar la pantalla. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    val item = MutableStateFlow<DownloadItem?>(null)
    val error = MutableStateFlow<String?>(null)
    private var loaded = false

    val player: ExoPlayer = ExoPlayer.Builder(application)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .build()
        .apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(e: PlaybackException) {
                    error.value = "No se puede reproducir este archivo en el dispositivo."
                }
            })
        }

    fun load(id: Long) {
        if (loaded) return
        loaded = true
        viewModelScope.launch {
            val found = getApplication<App>().database.downloads().get(id)
            item.value = found
            val uri = found?.localUri
            if (uri == null) {
                error.value = "El archivo ya no está disponible."
            } else {
                player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
                player.prepare()
                player.play()
            }
        }
    }

    override fun onCleared() = player.release()
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(id: Long, onBack: () -> Unit) {
    val model: PlayerViewModel = viewModel()
    model.load(id)
    val item by model.item.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val audio = item?.mediaType == MediaType.AUDIO.name

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.player.pause() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    player = model.player
                    keepScreenOn = true
                }
            },
            update = {
                it.controllerShowTimeoutMs = if (audio) 0 else 4000
                it.controllerHideOnTouch = !audio
                if (audio) it.showController()
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (audio) {
            Icon(Icons.Rounded.MusicNote, null, Modifier.size(120.dp).align(Alignment.Center).padding(bottom = 24.dp), tint = Violet)
        }
        Row(
            Modifier.align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.5f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
            Text(item?.title.orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(
                onClick = {
                    item?.let { current ->
                        current.localUri?.let { context.shareFile(it, current.mimeType, current.title) }
                    }
                },
            ) { Icon(Icons.Rounded.Share, "Compartir") }
        }
        error?.let { Text(it, Modifier.align(Alignment.Center).padding(32.dp), color = Color.White) }
    }
}
