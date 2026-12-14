package com.marco.nuvox.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.marco.nuvox.MainActivity
import com.marco.nuvox.R
import com.marco.nuvox.data.FavoriteSong
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.songArtworkUri
import com.marco.nuvox.player.PlaybackQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

class NuvoxWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val currentInQueue = PlaybackQueue.queueFlow.value.getOrNull(PlaybackQueue.currentIndexFlow.value)
        if (currentInQueue != null) {
            pushUpdate(
                context = context,
                title = currentInQueue.title,
                artist = currentInQueue.artist,
                thumbnail = songArtworkUri(context, currentInQueue.videoId, currentInQueue.thumbnail)?.toString().orEmpty(),
                isPlaying = PlaybackQueue.isPlayingFlow.value
            )
            return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = prefs.getString(KEY_TITLE, "Sin reproducir") ?: "Sin reproducir"
        val artist = prefs.getString(KEY_ARTIST, "Tocá para escuchar") ?: "Tocá para escuchar"
        val thumb = prefs.getString(KEY_THUMB, "") ?: ""
        val isPlaying = prefs.getBoolean(KEY_PLAYING, false)

        updateAllWidgets(context, title, artist, thumb, isPlaying)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appCtx = context.applicationContext
        val action = when (intent.action) {
            ACTION_PLAY_PAUSE -> PlaybackQueue.WidgetAction.PLAY_PAUSE
            ACTION_NEXT -> PlaybackQueue.WidgetAction.NEXT
            ACTION_PREV -> PlaybackQueue.WidgetAction.PREVIOUS
            ACTION_FAVORITE -> null
            else -> return
        }
        val pending = goAsync()
        widgetScope.launch {
            try {
                // El receptor tiene un tiempo limitado incluso si el servicio no responde.
                withTimeoutOrNull(8_000L) {
                    if (action != null) {
                        withContext(Dispatchers.Main.immediate) {
                            PlaybackQueue.handleWidgetAction(appCtx, action)
                        }
                    } else {
                        PlaybackQueue.awaitRestore()
                        val currentSong = PlaybackQueue.queueFlow.value
                            .getOrNull(PlaybackQueue.currentIndexFlow.value) ?: return@withTimeoutOrNull
                        FavoritesStore.toggleFavorite(
                            appCtx,
                            FavoriteSong(
                                videoId = currentSong.videoId,
                                title = currentSong.title,
                                artist = currentSong.artist,
                                thumbnail = currentSong.thumbnail,
                                addedAt = System.currentTimeMillis()
                            )
                        )
                        val isNowFav = FavoritesStore.getFavorites(appCtx).first().any { it.videoId == currentSong.videoId }
                        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putBoolean(KEY_FAV, isNowFav)
                            .apply()
                        updateAllWidgets(
                            context = appCtx,
                            title = currentSong.title,
                            artist = currentSong.artist,
                            thumbnail = currentSong.thumbnail,
                            isPlaying = PlaybackQueue.isPlayingFlow.value
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("NuvoxWidget", "Falló el control del widget (${error.javaClass.simpleName})")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "nuvox_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_THUMB = "thumbnail"
        private const val KEY_PLAYING = "is_playing"

        private const val ACTION_PLAY_PAUSE = "com.marco.nuvox.widget.ACTION_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.marco.nuvox.widget.ACTION_NEXT"
        private const val ACTION_PREV = "com.marco.nuvox.widget.ACTION_PREV"
        private const val ACTION_FAVORITE = "com.marco.nuvox.widget.ACTION_FAVORITE"
        private const val KEY_FAV = "is_favorite"

        private val widgetScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        @Volatile
        private var cachedThumbUrl: String = ""

        @Volatile
        private var cachedBitmap: Bitmap? = null

        fun pushUpdate(
            context: Context,
            title: String,
            artist: String,
            thumbnail: String,
            isPlaying: Boolean
        ) {
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_TITLE, title)
                .putString(KEY_ARTIST, artist)
                .putString(KEY_THUMB, thumbnail)
                .putBoolean(KEY_PLAYING, isPlaying)
                .apply()

            updateAllWidgets(appCtx, title, artist, thumbnail, isPlaying)
        }

        private fun updateAllWidgets(
            context: Context,
            title: String,
            artist: String,
            thumbnail: String,
            isPlaying: Boolean
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NuvoxWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val immediateBmp = if (thumbnail.isNotBlank() && thumbnail == cachedThumbUrl) {
                cachedBitmap
            } else null

            if (immediateBmp != null || thumbnail.isBlank()) {
                renderWidgets(context, manager, ids, title, artist, immediateBmp, isPlaying)
                return
            }

            val localCover = thumbnail.startsWith("content://${context.packageName}.localart/")
            renderWidgets(context, manager, ids, title, artist, if (localCover) null else cachedBitmap, isPlaying)

            widgetScope.launch {
                val bmp = runCatching {
                    if (localCover) {
                        val request = ImageRequest.Builder(context).data(Uri.parse(thumbnail))
                            .size(192).allowHardware(false).build()
                        return@runCatching context.imageLoader.execute(request).drawable?.toBitmap()
                    }
                    val conn = (URL(thumbnail).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    if (conn.responseCode in 200..299) {
                        // Tope de 2 MB y dimensiones razonables (hallazgo S-10):
                        // una imagen comprimida enorme podría decodificar a un
                        // bitmap gigante y tumbar el proceso del widget.
                        val bytes = conn.inputStream.use { input ->
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            var total = 0
                            while (true) {
                                val n = input.read(buf)
                                if (n == -1) break
                                total += n
                                if (total > 2 * 1024 * 1024) return@runCatching null
                                out.write(buf, 0, n)
                            }
                            out.toByteArray()
                        }
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (opts.outWidth !in 1..4096 || opts.outHeight !in 1..4096) {
                            null
                        } else {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    } else null
                }.getOrNull()

                if (context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_THUMB, "") != thumbnail) return@launch
                if (bmp != null) {
                    cachedThumbUrl = thumbnail
                    cachedBitmap = bmp
                }

                renderWidgets(context, manager, ids, title, artist, bmp ?: cachedBitmap.takeUnless { localCover }, isPlaying)
            }
        }

        private fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray,
            title: String,
            artist: String,
            bmp: Bitmap?,
            isPlaying: Boolean
        ) {
            ids.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.nuvox_app_widget)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist.ifBlank { "Tocá para escuchar" })
                views.setImageViewResource(
                    R.id.widget_play_pause,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                )

                if (bmp != null) {
                    views.setImageViewBitmap(R.id.widget_cover, bmp)
                } else {
                    views.setImageViewResource(R.id.widget_cover, android.R.drawable.ic_media_play)
                }

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openPending = PendingIntent.getActivity(
                    context,
                    0,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, openPending)

                val isFav = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_FAV, false)
                views.setImageViewResource(
                    R.id.widget_fav,
                    if (isFav) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off
                )
                views.setOnClickPendingIntent(
                    R.id.widget_fav,
                    buildBroadcastPending(context, ACTION_FAVORITE, 104)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_prev,
                    buildBroadcastPending(context, ACTION_PREV, 101)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_play_pause,
                    buildBroadcastPending(context, ACTION_PLAY_PAUSE, 102)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_next,
                    buildBroadcastPending(context, ACTION_NEXT, 103)
                )

                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildBroadcastPending(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, NuvoxWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
