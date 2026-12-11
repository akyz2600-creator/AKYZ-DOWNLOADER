package com.akyz.downloader.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.akyz.downloader.MainActivity
import com.akyz.downloader.R

object Notifications {
    private const val PROGRESS = "progress"
    private const val RESULT = "result"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(PROGRESS, "Descargas en curso", NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT, "Descargas terminadas", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private fun openApp(context: Context, destination: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_DESTINATION, destination)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, destination.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun progress(context: Context, title: String, done: Long, total: Long, cancel: PendingIntent): Notification {
        val percent = if (total > 0) (done * 100 / total).toInt() else 0
        return NotificationCompat.Builder(context, PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(if (total > 0) "$percent %" else "Descargando…")
            .setProgress(100, percent, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context, "downloads"))
            .addAction(0, "Cancelar", cancel)
            .build()
    }

    fun result(context: Context, id: Long, title: String, error: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(context, RESULT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (error == null) "Descarga completada" else "Descarga fallida")
            .setContentText(if (error == null) title else "$title: $error")
            .setContentIntent(openApp(context, if (error == null) "library" else "downloads"))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(RESULT_BASE + id.toInt(), notification)
    }

    private const val RESULT_BASE = 100_000
}
