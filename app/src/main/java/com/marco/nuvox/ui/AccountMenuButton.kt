package com.marco.nuvox.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.marco.nuvox.BuildConfig
import com.marco.nuvox.NuvoxProjectLinks
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.LibraryBackup
import com.marco.nuvox.data.LibraryImportResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.UpdatePlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

data class AccountMenuActions(
    val onHistory: () -> Unit = {},
    val onLogin: () -> Unit = {},
    val onDownloads: () -> Unit = {}
)

val LocalAccountMenuActions = compositionLocalOf { AccountMenuActions() }

suspend fun exportNuvoxBackupJson(context: Context): String = withContext(Dispatchers.IO) {
    LibraryBackup.exportLibrary(context)
}

suspend fun importNuvoxBackupJson(context: Context, rawJson: String): String = withContext(Dispatchers.IO) {
    val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    when (val result = LibraryBackup.importLibrary(context, rawJson, File(musicDir, "Nuvox"))) {
        is LibraryImportResult.Success -> result.summary()
        is LibraryImportResult.Error -> result.message
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountMenuButton(
    onNavigateSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    AppSettings.init(context)

    val isLoggedIn by YTMusicApi.isLoggedInFlow.collectAsState()
    val profilePhotoUrl by YTMusicApi.profilePhotoUrl.collectAsState()
    val actions = LocalAccountMenuActions.current

    var showMenu by remember { mutableStateOf(false) }
    val activeAccount = AppSettings.activeAccount
    val accounts = AppSettings.googleAccounts
    val accentColor = Color(AppSettings.accentColorHex)

    val displayPhoto = remember(isLoggedIn, profilePhotoUrl, activeAccount?.photoUrl) {
        when {
            !isLoggedIn -> null
            !profilePhotoUrl.isNullOrBlank() -> profilePhotoUrl
            !activeAccount?.photoUrl.isNullOrBlank() -> activeAccount?.photoUrl
            else -> null
        }
    }

    // Reintento automático de la foto: si al abrir el menú hay sesión pero no
    // foto, se pide una sola vez y se guarda en la cuenta y en el snapshot.
    // Antes la cuenta quedaba sin foto hasta entrar a Ajustes.
    LaunchedEffect(showMenu, isLoggedIn, activeAccount?.id, activeAccount?.photoUrl) {
        if (!showMenu || !isLoggedIn) return@LaunchedEffect
        val account = activeAccount ?: return@LaunchedEffect
        if (!account.photoUrl.isNullOrBlank()) return@LaunchedEffect

        val photo = try {
            withTimeoutOrNull(8_000L) {
                withContext(Dispatchers.IO) { YTMusicApi.refreshProfilePhoto(context) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        if (!photo.isNullOrBlank()) {
            AppSettings.updateAccountPhoto(account.id, photo)
            AppSettings.saveSessionSnapshot(context, account.id)
        }
    }

    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(accentColor)
            .clickable { showMenu = true },
        contentAlignment = Alignment.Center
    ) {
        if (isLoggedIn && !displayPhoto.isNullOrBlank()) {
            AsyncImage(
                model = displayPhoto,
                contentDescription = "Cuenta",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription = "Cuenta",
                tint = Color.Black,
                modifier = Modifier.size(24.dp)
            )
        }
    }

    if (showMenu) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMenu = false },
            sheetState = sheetState,
            containerColor = Color(0xFF161616),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color.Gray) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                if (isLoggedIn || accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!displayPhoto.isNullOrBlank()) {
                                AsyncImage(
                                    model = displayPhoto,
                                    contentDescription = "Cuenta",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAccount?.name ?: if (isLoggedIn) "Tu cuenta de Google" else "Modo sin cuenta",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = activeAccount?.email?.takeIf { it.isNotBlank() }
                                    ?: "Tocá otra cuenta abajo para cambiar al instante",
                                color = Color(0xFFA7A7A7),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = {
                                showMenu = false
                                AppSettings.prepareForAddAccount(context)
                                actions.onLogin()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Agregar", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (accounts.size > 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEach { acc ->
                                val isCurrent = isLoggedIn && acc.id == activeAccount?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCurrent) accentColor.copy(alpha = 0.14f) else Color(0xFF222222))
                                        .border(
                                            width = 1.dp,
                                            color = if (isCurrent) accentColor.copy(alpha = 0.5f) else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            if (!isCurrent) {
                                                val switched = AppSettings.switchToAccount(context, acc.id)
                                                showMenu = false
                                                if (switched) {
                                                    Toast.makeText(context, "Cambiaste a ${acc.name}", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "Iniciá sesión nuevamente en ${acc.name}", Toast.LENGTH_LONG).show()
                                                    actions.onLogin()
                                                }
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isCurrent) Icons.Rounded.CheckCircle else Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        tint = if (isCurrent) accentColor else Color.LightGray,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = acc.name,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isCurrent) {
                                        Text("ACTIVA", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    } else {
                                        Text("Usar", color = Color.Gray, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    AccountMenuRow(
                        icon = Icons.Rounded.AccountCircle,
                        title = "Iniciar sesión con Google",
                        subtitle = "Sincronizá tus recomendaciones y cuentas"
                    ) {
                        showMenu = false
                        AppSettings.prepareForAddAccount(context)
                        actions.onLogin()
                    }
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                AccountMenuRow(
                    icon = Icons.Rounded.Download,
                    title = "Descargas offline",
                    subtitle = "Canciones y episodios guardados en el teléfono"
                ) {
                    showMenu = false
                    actions.onDownloads()
                }

                AccountMenuRow(
                    icon = Icons.Rounded.History,
                    title = "Historial de reproducción",
                    subtitle = "Últimas canciones que escuchaste en Nuvox"
                ) {
                    showMenu = false
                    actions.onHistory()
                }

                AccountMenuRow(
                    icon = Icons.Rounded.Settings,
                    title = "Ajustes",
                    subtitle = "Reproductor, apariencia, región, SponsorBlock y audio"
                ) {
                    showMenu = false
                    onNavigateSettings()
                }
            }
        }
    }

}

@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Color(0xFFA7A7A7), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuvoxFaqBottomSheet(
    onStartInteractiveTour: () -> Unit,
    onDismiss: () -> Unit
) {
    val accentColor = Color(AppSettings.accentColorHex)
    val faqs = remember {
        listOf(
            "¿Cómo cambio entre el reproductor clásico y pantalla completa?" to
                    "En el reproductor tocá el ícono de expandir arriba a la derecha (al lado de Canción/Video), o entrá en Ajustes > Apariencia > Estilo del reproductor para elegir el modo inmersivo estilo Spotify.",
            "¿Cómo busco una canción tarareando, cantando o escuchando?" to
                    "En Buscar, tocá el micrófono y acercá el celular a la música o tarareá. En el resultado de Google, tocá Compartir y elegí Nuvox. Se abre la pestaña Canciones con el título compartido. Tocá la versión que querés escuchar.",
            "¿Cómo funcionan las múltiples cuentas de Google?" to
                    "En el menú de tu foto de perfil o en Ajustes > Cuentas podés vincular varias cuentas y cambiar entre ellas con un toque sin perder tus sesiones.",
            "¿Cómo descargo canciones o playlists enteras para escuchar sin internet?" to
                    "Tocá los 3 puntos (⋮) en cualquier canción, episodio de podcast o playlist y elegí 'Descargar'. Todo queda guardado en Tu Biblioteca > Descargas.",
            "¿Qué hace SponsorBlock en Nuvox?" to
                    "Detecta y salta automáticamente introducciones habladas sin música en videoclips y segmentos publicitarios en podcasts.",
            "¿Cómo hago una copia de seguridad si cambio de celular?" to
                    "Abrí el menú de tu perfil arriba a la derecha y tocá 'Exportar copia de seguridad (.json)'. Luego importala desde el mismo menú en tu nuevo teléfono."
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161616)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Ayuda y Preguntas Frecuentes", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Todo lo que necesitás saber para aprovechar Nuvox al máximo", color = Color.Gray, fontSize = 13.sp)

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onStartInteractiveTour,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ver guía interactiva paso a paso (Pop-ups)", fontWeight = FontWeight.ExtraBold)
            }

            Spacer(modifier = Modifier.height(16.dp))

            faqs.forEach { (q, a) ->
                var expanded by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF202020))
                        .clickable { expanded = !expanded }
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(q, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            text = a,
                            color = Color(0xFFD1D5DB),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuvoxAboutBottomSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val versionName = BuildConfig.VERSION_NAME
    val versionCode = BuildConfig.VERSION_CODE

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161616)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NuvoxAboutContent(versionName, NuvoxProjectLinks.ANDROID_RELEASES)

            Spacer(modifier = Modifier.height(18.dp))

            CheckForUpdates(context, UpdatePlatform.ANDROID, versionName)
            Spacer(modifier = Modifier.height(8.dp))
            AboutCardRow(
                icon = Icons.Rounded.Share,
                title = "Compartir Nuvox con amigos",
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Probá Nuvox Music para Android (Música, Podcasts, SponsorBlock y Descargas): ${NuvoxProjectLinks.REPOSITORY}")
                    }
                    context.startActivity(Intent.createChooser(intent, "Compartir Nuvox"))
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            AboutCardRow(
                icon = Icons.Rounded.PhoneAndroid,
                title = "Información del dispositivo",
                subtitle = "Tocar para copiar datos técnicos al portapapeles",
                onClick = {
                    val info = """
                        App: Nuvox v$versionName ($versionCode)
                        Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})
                        Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
                        Región catálogo: ${AppSettings.catalogCountry}
                        Estilo reproductor: ${AppSettings.playerLayoutStyle.name}
                    """.trimIndent()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Info Dispositivo Nuvox", info))
                    Toast.makeText(context, "Información del dispositivo copiada", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun AboutCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF202020))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Color.Gray, fontSize = 11.sp)
            }
        }
    }
}
