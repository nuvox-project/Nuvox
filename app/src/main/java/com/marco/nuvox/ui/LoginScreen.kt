package com.marco.nuvox.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.marco.nuvox.data.AppSecurity
import com.marco.nuvox.data.AppSettings
import com.marco.nuvox.data.YTMusicApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject
import org.json.JSONTokener

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://music.youtube.com/"
private const val MUSIC_COOKIE_DOMAIN = "https://music.youtube.com"

private val ACCOUNTS_HOST_REGEX = Regex("""https://(accounts\.google\.[a-z.]+)/""")

// Lista blanca estricta de dominios permitidos durante el flujo OAuth/WebLogin de Google
private val ALLOWED_LOGIN_HOST_SUFFIXES = listOf(
    "google.com",
    "youtube.com",
    "gstatic.com",
    "googleusercontent.com",
    "googleapis.com",
    "gvt1.com"
)

private fun isAllowedLoginUrl(url: String): Boolean {
    return runCatching {
        val uri = android.net.Uri.parse(url)
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        val isRegionalGoogleAccounts = Regex("""^accounts\.google\.(com|co\.[a-z]{2}|com\.[a-z]{2}|[a-z]{2})$""").matches(host)
        isRegionalGoogleAccounts || ALLOWED_LOGIN_HOST_SUFFIXES.any { allowed ->
            host == allowed || host.endsWith(".$allowed")
        }
    }.getOrDefault(false)
}

private fun secureAuthLog(message: String) {
    if (AppSettings.debugLogs) {
        android.util.Log.d("NuvoxAuth", AppSecurity.sanitizeLogMessage(message))
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun clearLoginCookies() {
    val manager = CookieManager.getInstance()
    manager.removeAllCookies { manager.flush() }
}

private const val PROFILE_PHOTO_JS = """
(function() {
    function findImgSrcIn(el) {
        if (!el) return null;
        if (el.tagName === 'IMG' && el.src) return el.src;
        var innerImg = el.querySelector && el.querySelector('img');
        if (innerImg && innerImg.src) return innerImg.src;
        if (el.shadowRoot) {
            var shadowImg = el.shadowRoot.querySelector('img');
            if (shadowImg && shadowImg.src) return shadowImg.src;
        }
        return null;
    }
    function collect(root, avatarEls, allImgs) {
        var all = root.querySelectorAll('*');
        for (var i = 0; i < all.length; i++) {
            var el = all[i];
            if (el.id && el.id.toLowerCase().indexOf('avatar') !== -1) {
                avatarEls.push(el);
            }
            if (el.tagName === 'IMG' && el.src) {
                allImgs.push(el.src);
            }
            if (el.shadowRoot) collect(el.shadowRoot, avatarEls, allImgs);
        }
    }
    var avatarEls = [];
    var allImgs = [];
    collect(document, avatarEls, allImgs);

    var avatarSrcs = [];
    for (var j = 0; j < avatarEls.length; j++) {
        var src = findImgSrcIn(avatarEls[j]);
        if (src) avatarSrcs.push(src);
    }

    var googleImgs = allImgs.filter(function(src) {
        return src.indexOf('googleusercontent.com') !== -1;
    });

    return JSON.stringify({
        chosen: avatarSrcs[0] || null,
        avatarIdMatches: avatarSrcs,
        allGoogleImgs: googleImgs
    });
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onLoginSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var detectedAccountsHost by rememberSaveable { mutableStateOf("accounts.google.com") }
    var loginCompleted by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        onDispose {
            // Al recrear la actividad, el nuevo WebView necesita las cookies del login en curso.
            if (!loginCompleted && context.findActivity()?.isChangingConfigurations != true) {
                AppSettings.cancelPendingAddAccount(context)
                clearLoginCookies()
            }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        onReset = null,
        onRelease = { view: WebView ->
            view.webViewClient = WebViewClient()
            view.stopLoading()
            if (context.findActivity()?.isChangingConfigurations != true) {
                view.clearCache(true)
                view.clearFormData()
                view.clearHistory()
            }
            view.destroy()
        },
        factory = {
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = false
                    // Hardening de seguridad del WebView
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        safeBrowsingEnabled = true
                    }
                    saveFormData = false
                }

                webViewClient = object : WebViewClient() {
                    private var loginJob: Job? = null

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        if (!isAllowedLoginUrl(url)) {
                            secureAuthLog("Navegación bloqueada por seguridad hacia URL no autorizada: $url")
                            return true // Bloquea la carga
                        }

                        ACCOUNTS_HOST_REGEX.find(url)?.groupValues?.get(1)?.let { host ->
                            if (host != detectedAccountsHost) {
                                secureAuthLog("Dominio de accounts detectado: $host")
                                detectedAccountsHost = host
                            }
                        }
                        return false
                    }

                    override fun onPageStarted(
                        view: WebView?,
                        url: String?,
                        favicon: android.graphics.Bitmap?
                    ) {
                        super.onPageStarted(view, url, favicon)
                        if (url != null && !isAllowedLoginUrl(url)) {
                            view?.stopLoading()
                            return
                        }
                        secureAuthLog("onPageStarted: host=${android.net.Uri.parse(url.orEmpty()).host}")
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (loginCompleted || loginJob?.isActive == true) return

                        val musicCookie = CookieManager.getInstance().getCookie(MUSIC_COOKIE_DOMAIN)
                        val accountsCookie = CookieManager.getInstance()
                            .getCookie("https://$detectedAccountsHost")

                        secureAuthLog(
                            "onPageFinished: accountsHost=$detectedAccountsHost, " +
                                    "tieneSAPISID=${musicCookie?.contains("SAPISID") == true}"
                        )

                        if (musicCookie != null && musicCookie.contains("SAPISID")) {
                            loginJob = scope.launch {
                                YTMusicApi.loginWithCookies(
                                    context = context,
                                    musicCookie = musicCookie,
                                    accountsCookie = accountsCookie,
                                    accountsHost = detectedAccountsHost
                                )

                                // La foto se busca DESPUÉS del login: recién ahí
                                // YTMusicApi tiene la cookie de sesión y la de
                                // accounts.google. Antes se intentaba con las
                                // cookies del WebView ya limpias y siempre fallaba.
                                val photo = withTimeoutOrNull(8_000L) {
                                    YTMusicApi.refreshProfilePhoto(context)
                                } ?: withTimeoutOrNull(3_500L) {
                                    awaitProfilePhotoFromWebView(view)
                                }
                                if (!photo.isNullOrBlank()) {
                                    YTMusicApi.cacheProfilePhotoUrl(context, photo)
                                } else {
                                    secureAuthLog("No se encontró foto de perfil tras el reintento")
                                }

                                // Registrar la cuenta ANTES de navegar. Es el único
                                // punto de creación: evita la cuenta fantasma y los
                                // duplicados al agregar una cuenta.
                                ensureActive()
                                AppSettings.onLoginDetected(context)
                                loginCompleted = true

                                // Una vez capturadas y cifradas las cookies en AppSettings,
                                // limpiamos las cookies residuales del WebView por seguridad
                                clearLoginCookies()
                                onLoginSuccess()
                            }
                        }
                    }
                }

                loadUrl(LOGIN_URL)
            }
        }
    )
}

private data class ProfilePhotoResult(
    val chosen: String?,
    val avatarIdMatches: List<String>,
    val allGoogleImgs: List<String>
)

private fun parseProfilePhotoResult(rawResult: String?): ProfilePhotoResult {
    if (rawResult.isNullOrBlank() || rawResult == "null") {
        return ProfilePhotoResult(chosen = null, avatarIdMatches = emptyList(), allGoogleImgs = emptyList())
    }
    return try {
        val jsonString = JSONTokener(rawResult).nextValue() as? String
            ?: return ProfilePhotoResult(null, emptyList(), emptyList())
        val obj = JSONObject(jsonString)

        fun readStringList(key: String): List<String> {
            val arr = obj.optJSONArray(key) ?: return emptyList()
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
            }
            return list
        }

        ProfilePhotoResult(
            chosen = obj.optString("chosen").takeIf { it.isNotBlank() && it != "null" },
            avatarIdMatches = readStringList("avatarIdMatches"),
            allGoogleImgs = readStringList("allGoogleImgs")
        )
    } catch (e: Exception) {
        ProfilePhotoResult(null, emptyList(), emptyList())
    }
}

private fun runProfilePhotoExtraction(
    view: WebView?,
    attempt: Int = 1,
    onResult: (photoUrl: String?, avatarIdMatches: List<String>, retryScheduled: Boolean) -> Unit
) {
    view?.evaluateJavascript(PROFILE_PHOTO_JS) { rawResult ->
        val parsed = parseProfilePhotoResult(rawResult)
        if (parsed.chosen == null && attempt == 1) {
            view.postDelayed({
                if (view.isAttachedToWindow) {
                    runProfilePhotoExtraction(view, attempt = 2, onResult = onResult)
                }
            }, 2000L)
            onResult(null, parsed.avatarIdMatches, true)
        } else {
            onResult(parsed.chosen, parsed.avatarIdMatches, false)
        }
    }
}

/**
 * Espera el resultado de [runProfilePhotoExtraction] (incluido el reintento de
 * 2 s) con un tope de tiempo, para poder usarlo antes de destruir el WebView.
 */
private suspend fun awaitProfilePhotoFromWebView(
    view: WebView?,
    timeoutMs: Long = 3_500L
): String? = withTimeoutOrNull(timeoutMs) {
    suspendCancellableCoroutine { cont ->
        runProfilePhotoExtraction(view) { photoUrl, _, retryScheduled ->
            // El primer intento puede programar un reintento: esperamos el
            // segundo resultado. Si el timeout ya canceló, no hacemos nada.
            if (!retryScheduled && cont.isActive) {
                cont.resume(photoUrl)
            }
        }
    }
}
