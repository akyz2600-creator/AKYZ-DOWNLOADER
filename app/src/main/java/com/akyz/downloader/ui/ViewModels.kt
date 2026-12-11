package com.akyz.downloader.ui

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akyz.downloader.App
import com.akyz.downloader.core.DownloadOption
import com.akyz.downloader.core.LinkParser
import com.akyz.downloader.core.MediaInfo
import com.akyz.downloader.core.ParsedLink
import com.akyz.downloader.core.Platform
import com.akyz.downloader.data.DownloadItem
import com.akyz.downloader.data.DownloadRepository
import com.akyz.downloader.data.DownloadStatus
import com.akyz.downloader.data.MediaResolver
import com.akyz.downloader.data.ResolveException
import com.akyz.downloader.data.Settings
import com.akyz.downloader.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi

class HomeViewModel(
    private val handle: SavedStateHandle,
    settings: SettingsStore,
) : ViewModel() {
    val text: StateFlow<String> = handle.getStateFlow("text", "")
    val settings = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private var lastClipboard: String? = null

    fun onText(value: String) {
        handle["text"] = value
    }

    /** Rellena el campo con un enlace nuevo del portapapeles, sin pisar lo que ya se pegó. */
    fun onClipboard(value: String) {
        val url = LinkParser.extractUrl(value) ?: return
        if (url == lastClipboard || LinkParser.parse(url) !is ParsedLink.Supported) return
        lastClipboard = url
        onText(url)
    }
}

sealed interface PreviewState {
    data object Loading : PreviewState
    data class Error(val message: String) : PreviewState
    data class Ready(val info: MediaInfo, val preferHighest: Boolean) : PreviewState
}

class PreviewViewModel(
    handle: SavedStateHandle,
    private val resolver: MediaResolver,
    private val repository: DownloadRepository,
    private val settings: SettingsStore,
) : ViewModel() {
    private val url: String = handle.get<String>("url").orEmpty()
    val state = MutableStateFlow<PreviewState>(PreviewState.Loading)

    /** Enlace de plataforma reconocido, para abrirlo en su app si falla la vista previa. */
    val link = (LinkParser.parse(url) as? ParsedLink.Supported)
        ?.takeIf { it.platform == Platform.YOUTUBE || it.platform == Platform.TIKTOK }

    init {
        load()
    }

    fun load() {
        state.value = PreviewState.Loading
        viewModelScope.launch {
            state.value = when (val link = LinkParser.parse(url)) {
                is ParsedLink.Invalid -> PreviewState.Error(link.reason)
                is ParsedLink.Supported -> try {
                    PreviewState.Ready(resolver.resolve(link), settings.settings.first().preferHighest)
                } catch (e: ResolveException) {
                    PreviewState.Error(e.message.orEmpty())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    PreviewState.Error("No se pudo leer el enlace.")
                }
            }
        }
    }

    fun download(info: MediaInfo, option: DownloadOption, onQueued: () -> Unit) {
        viewModelScope.launch {
            repository.enqueue(info, option)
            onQueued()
        }
    }
}

class DownloadsViewModel(private val repository: DownloadRepository) : ViewModel() {
    val items = repository.items.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cancel(item: DownloadItem) = viewModelScope.launch { repository.cancel(item.id) }
    fun retry(item: DownloadItem) = viewModelScope.launch { repository.retry(item.id) }
    fun remove(item: DownloadItem) = viewModelScope.launch { repository.removeFromHistory(item) }
}

data class LibraryState(val items: List<DownloadItem> = emptyList(), val missing: Set<Long> = emptySet())

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(private val repository: DownloadRepository) : ViewModel() {
    val state = repository.items
        .mapLatest { all ->
            val done = all.filter { it.status == DownloadStatus.COMPLETED }
            LibraryState(done, repository.missingIds(done))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LibraryState())

    private val channel = Channel<String>(Channel.BUFFERED)
    val messages = channel.receiveAsFlow()

    fun delete(item: DownloadItem) = viewModelScope.launch {
        if (!repository.deleteFile(item)) channel.send("Android no permitió borrar el archivo.")
    }

    fun rename(item: DownloadItem, title: String) = viewModelScope.launch {
        if (!repository.rename(item, title)) channel.send("No se pudo cambiar el nombre.")
    }

    fun import(uri: Uri) = viewModelScope.launch {
        try {
            repository.import(uri)
            channel.send("Archivo importado.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            channel.send(e.message ?: "No se pudo importar.")
        }
    }
}

class SettingsViewModel(
    private val store: SettingsStore,
    private val repository: DownloadRepository,
) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    fun update(value: Settings) = viewModelScope.launch { store.update(value) }
    fun clearHistory() = viewModelScope.launch { repository.clearHistory() }
}

private fun CreationExtras.app() = this[APPLICATION_KEY] as App

val ViewModels = viewModelFactory {
    initializer { HomeViewModel(createSavedStateHandle(), app().settings) }
    initializer {
        PreviewViewModel(createSavedStateHandle(), app().resolver, app().repository, app().settings)
    }
    initializer { DownloadsViewModel(app().repository) }
    initializer { LibraryViewModel(app().repository) }
    initializer { SettingsViewModel(app().settings, app().repository) }
}
