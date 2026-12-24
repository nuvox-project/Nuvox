package com.marco.nuvox

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.SharedSongSearch
import com.marco.nuvox.data.SpotifyLinkResolver
import com.marco.nuvox.data.SpotifyPlaylistImporter
import com.marco.nuvox.data.parseSharedSong
import com.marco.nuvox.player.PlaybackQueue
import com.marco.nuvox.player.rememberMediaController
import com.marco.nuvox.data.UpdatePlatform
import com.marco.nuvox.ui.StartupUpdateNotice
import com.marco.nuvox.ui.MainScreen
import com.marco.nuvox.ui.NuvoxOnboardingOverlay
import com.marco.nuvox.ui.PlaybackShortcut
import com.marco.nuvox.ui.WelcomeCoverScreen
import com.marco.nuvox.ui.nuvoxAndroidWelcomeConfig
import com.marco.nuvox.ui.playbackShortcut
import com.marco.nuvox.ui.shouldShowWelcomeCover
import com.marco.nuvox.ui.theme.NuvoxTheme

class MainActivity : ComponentActivity() {

    // Enlace recibido desde otra app o desde la confirmación del portapapeles.
    private var incomingLink by mutableStateOf<String?>(null)
    private var incomingShortcut by mutableStateOf<PlaybackShortcut?>(null)
    private var sharedSong by mutableStateOf<SharedSongSearch?>(null)

    private fun handleIncoming(intent: Intent?) {
        if (intent == null) return
        playbackShortcut(intent)?.let {
            sharedSong = null
            incomingLink = null
            incomingShortcut = it
            return
        }
        val clip = intent.clipData
        val item = if (clip != null && clip.itemCount > 0) clip.getItemAt(0) else null
        val share = when (val action = intent.action) {
            Intent.ACTION_SEND -> classifyIncomingShare(
                action, intent.getCharSequenceExtra(Intent.EXTRA_TEXT), item?.text, item?.uri?.toString(), intent.dataString
            )
            Intent.ACTION_PROCESS_TEXT -> classifyIncomingShare(action, intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT))
            Intent.ACTION_VIEW -> classifyIncomingShare(action, intent.dataString)
            else -> return
        } ?: return
        incomingShortcut = null
        clipboardPrompt = null
        incomingLink = when (share) {
            is IncomingShare.Playlist -> share.link
            is IncomingShare.SpotifyLink -> share.link
            is IncomingShare.Song -> null
        }
        sharedSong = if (share is IncomingShare.Song) {
            parseSharedSong(
                share.text,
                intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT),
                intent.getCharSequenceExtra(Intent.EXTRA_TITLE),
                item?.text
            )
        } else null
    }

    // Ofrece abrir el enlace de Spotify detectado en el portapapeles.
    private var clipboardPrompt by mutableStateOf<String?>(null)

    private fun clipKey(text: String): String =
        SpotifyPlaylistImporter.extractPlaylistId(text) ?: SpotifyLinkResolver.extractTrackId(text) ?: text

    private fun markClipPrompted(text: String) {
        getSharedPreferences("nuvox_clip", Context.MODE_PRIVATE)
            .edit().putString("last_prompted", clipKey(text)).apply()
    }

    private fun checkClipboardForSpotify() {
        if (incomingLink != null || sharedSong != null || clipboardPrompt != null) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        // Solo leer contenido de texto: no inspeccionar imágenes, archivos ni
        // datos de otras apps que no tengan que ver con un link (hallazgo S-12).
        val description = clip.description
        val isText = description?.hasMimeType("text/plain") == true ||
            description?.hasMimeType("text/uri-list") == true
        if (!isText || clip.itemCount <= 0) return
        val clipText: String? = try {
            clip.getItemAt(0).coerceToText(this)?.toString()
        } catch (_: Exception) {
            null
        }
        val text = clipText ?: return
        // Descarta textos enormes o que ni siquiera parezcan un link.
        if (text.length > 2048) return
        if (!text.startsWith("http", ignoreCase = true) &&
            !text.startsWith("spotify:", ignoreCase = true)
        ) return
        if (SpotifyPlaylistImporter.extractPlaylistId(text) == null &&
            !SpotifyPlaylistImporter.isShortLink(text) && !SpotifyLinkResolver.looksLikeSpotifyTrack(text)
        ) return
        val last = getSharedPreferences("nuvox_clip", Context.MODE_PRIVATE).getString("last_prompted", null)
        if (last == clipKey(text)) return
        clipboardPrompt = text
    }

    // Desde Android 10 solo se puede leer el portapapeles cuando la app tiene el foco.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) checkClipboardForSpotify()
    }

    override fun onResume() {
        super.onResume()
        // Asegurar que la pantalla no quede forzada encendida y respete el tiempo de apagado del sistema
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.keepScreenOn = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sharedSong?.let {
            outState.putBundle("pendingSongShare", Bundle().apply {
                putString("query", it.query)
                putString("link", it.googleLink)
            })
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Forzar orientación vertical estricta para evitar rotaciones o deformaciones no deseadas
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        AppSettings.init(applicationContext)
        AppSettings.syncAccountsState(this)

        // Solo en el arranque limpio: si el sistema recrea la Activity no se vuelve a reproducir el mismo link.
        if (savedInstanceState == null) handleIncoming(intent)
        else savedInstanceState.getBundle("pendingSongShare")?.let {
            sharedSong = SharedSongSearch(it.getString("query"), it.getString("link"))
        }

        setContent {
            NuvoxTheme {
                val controllerState = rememberMediaController()
                val controller = controllerState.value
                val coroutineScope = rememberCoroutineScope()
                var openImportDialogTick by remember { mutableIntStateOf(0) }
                var showWelcomeCover by remember {
                    mutableStateOf(
                        shouldShowWelcomeCover(
                            hasSeen = AppSettings.hasSeenWelcomeCover,
                            showOnStartup = AppSettings.showWelcomeOnStartup
                        )
                    )
                }
                var welcomeShowOnStartup by remember { mutableStateOf(AppSettings.showWelcomeOnStartup) }
                val replayRequested = AppSettings.welcomeCoverReplayRequested
                LaunchedEffect(replayRequested) {
                    if (replayRequested) {
                        welcomeShowOnStartup = AppSettings.showWelcomeOnStartup
                        showWelcomeCover = true
                        AppSettings.consumeWelcomeCoverRequest()
                    }
                }
                val dismissWelcomeCover: (Boolean) -> Unit = { openImport ->
                    AppSettings.updateWelcomeCover(
                        hasSeen = true,
                        showOnStartup = welcomeShowOnStartup
                    )
                    showWelcomeCover = false
                    if (openImport) openImportDialogTick += 1
                }
                val appIcon = remember {
                    applicationInfo.loadIcon(packageManager).toBitmap(192, 192).asImageBitmap()
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MainScreen(
                            controller = controller,
                            onSongClick = { songs, index ->
                                if (controller != null) {
                                    PlaybackQueue.playFrom(songs, index, controller, coroutineScope)
                                }
                            },
                            incomingLink = incomingLink,
                            onIncomingLinkConsumed = { incomingLink = null },
                            incomingShortcut = incomingShortcut,
                            onShortcutConsumed = { incomingShortcut = null },
                            sharedSong = sharedSong,
                            onSharedSongConsumed = { sharedSong = null },
                            openImportDialogTick = openImportDialogTick
                        )

                        clipboardPrompt?.let { link ->
                            val isPlaylist = SpotifyPlaylistImporter.extractPlaylistId(link) != null
                            val isShortLink = SpotifyPlaylistImporter.isShortLink(link)
                            val action = when {
                                isPlaylist -> "Importar"
                                isShortLink -> "Abrir"
                                else -> "Reproducir"
                            }
                            val prompt = when {
                                isPlaylist -> "¿Querés importar esta playlist en Nuvox?"
                                isShortLink -> "¿Querés abrir este enlace en Nuvox?"
                                else -> "¿Querés reproducir esa canción en Nuvox?"
                            }
                            AlertDialog(
                                onDismissRequest = {
                                    markClipPrompted(link)
                                    clipboardPrompt = null
                                },
                                containerColor = Color(0xFF1A1A1A),
                                title = { Text("Link de Spotify copiado", color = Color.White) },
                                text = { Text(prompt, color = Color(0xFFB3B3B3)) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        markClipPrompted(link)
                                        clipboardPrompt = null
                                        incomingLink = link
                                    }) { Text(action, color = Color(0xFF1ED760)) }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        markClipPrompted(link)
                                        clipboardPrompt = null
                                    }) { Text("Ahora no", color = Color.Gray) }
                                }
                            )
                        }

                        StartupUpdateNotice(
                            storageContext = applicationContext,
                            platform = UpdatePlatform.ANDROID,
                            installedVersion = BuildConfig.VERSION_NAME,
                            visible = clipboardPrompt == null && !showWelcomeCover
                        )

                        // Guía interactiva paso a paso (aparece la primera vez o al repetirla desde Cuenta)
                        if (!showWelcomeCover) {
                            NuvoxOnboardingOverlay()
                        }

                        if (showWelcomeCover) {
                            BackHandler { dismissWelcomeCover(false) }
                            WelcomeCoverScreen(
                                config = remember { nuvoxAndroidWelcomeConfig(BuildConfig.VERSION_NAME) },
                                logo = {
                                    Image(
                                        bitmap = appIcon,
                                        contentDescription = "Logo de Nuvox",
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                },
                                showOnStartup = welcomeShowOnStartup,
                                onShowOnStartupChange = { welcomeShowOnStartup = it },
                                onPrimaryAction = { dismissWelcomeCover(false) },
                                onSecondaryAction = { dismissWelcomeCover(true) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}
