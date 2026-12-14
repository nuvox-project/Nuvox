package com.marco.nuvox.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.marco.nuvox.R

object DownloadNotifications {
    const val CHANNEL_ID = "nuvox_downloads_channel"
    private const val CHANNEL_NAME = "Descargas"

    /**
     * Crea el canal de notificaciones (obligatorio en Android 8+).
     * Es seguro llamarlo varias veces, el sistema ignora duplicados.
     */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW // Sin sonido, no molesta al usuario
            ).apply {
                description = "Progreso de descargas de audio y video"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * Construye la notificación que se muestra mientras dura la descarga.
     */
    fun buildDownloadingNotification(
        context: Context,
        songTitle: String,
        isVideo: Boolean = false
    ): NotificationCompat.Builder {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(if (isVideo) "Descargando video" else "Descargando audio")
            .setContentText(songTitle)
            .setSmallIcon(R.drawable.ic_stat_download) // <-- ícono simple, no el mipmap
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
    }
}
