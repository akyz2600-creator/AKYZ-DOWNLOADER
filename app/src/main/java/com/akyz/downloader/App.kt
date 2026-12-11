package com.akyz.downloader

import android.app.Application
import com.akyz.downloader.data.AppDatabase
import com.akyz.downloader.data.DownloadRepository
import com.akyz.downloader.data.MediaResolver
import com.akyz.downloader.data.MediaStorage
import com.akyz.downloader.data.Network
import com.akyz.downloader.data.SettingsStore
import com.akyz.downloader.work.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Contenedor de dependencias de la app. */
class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database by lazy { AppDatabase.create(this) }
    val storage by lazy { MediaStorage(this) }
    val settings by lazy { SettingsStore(this) }
    val resolver by lazy { MediaResolver(Network.metadata, Network.files) }
    val fileClient by lazy { Network.files }
    val repository by lazy { DownloadRepository(this, database.downloads(), storage, settings) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }
}
