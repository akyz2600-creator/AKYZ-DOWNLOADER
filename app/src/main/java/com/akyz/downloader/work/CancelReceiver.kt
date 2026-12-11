package com.akyz.downloader.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akyz.downloader.App
import kotlinx.coroutines.launch

/** Botón "Cancelar" de la notificación. */
class CancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(DownloadWorker.KEY_ID, -1)
        val app = context.applicationContext as App
        val pending = goAsync()
        app.scope.launch {
            try {
                app.repository.cancel(id)
            } finally {
                pending.finish()
            }
        }
    }
}
