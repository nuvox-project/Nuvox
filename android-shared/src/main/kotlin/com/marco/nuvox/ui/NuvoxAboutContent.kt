package com.marco.nuvox.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.marco.nuvox.NuvoxProjectLinks

@Composable
internal fun NuvoxAboutContent(versionName: String, releasesUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appInfo = context.applicationInfo
    val packageManager = context.packageManager
    val name = remember(appInfo, packageManager) { appInfo.loadLabel(packageManager).toString() }
    val icon = remember(appInfo, packageManager) {
        appInfo.loadIcon(packageManager).toBitmap(144, 144).asImageBitmap()
    }
    val uriHandler = LocalUriHandler.current

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(icon, contentDescription = null, modifier = Modifier.size(56.dp))
            Column {
                Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("v$versionName", color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
            }
        }
        FilledTonalButton(
            onClick = { uriHandler.openUri(NuvoxProjectLinks.REPOSITORY) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Repositorio en GitHub") }
        FilledTonalButton(
            onClick = { uriHandler.openUri(releasesUrl) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Releases") }
    }
}
