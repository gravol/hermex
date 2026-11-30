package com.gravol.hermesclone.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gravol.hermesclone.util.LinkPreviewRules

/**
 * vc80 "Open links in Hermes Agent" ON destination: bounded in-app WebView.
 *
 * Hard limits (privacy contract, work/chat-settings-vc80/LEDGER.md):
 *  - javaScriptEnabled = false — no JS bridge, no scripts, ever;
 *  - file/content/blob navigation blocked: only http/https loads inside the WebView;
 *  - the app's gateway cookies/tokens are NEVER handed to the WebView (separate stack),
 *    and all WebView cookies/site data are cleared when the screen closes;
 *  - back navigates history first, closes at the root; loading + error states handled;
 *  - "Open in browser" is the user's explicit escape hatch to the system browser.
 */
@SuppressLint("SetJavaScriptEnabled") // deliberately never enabled — see contract above
@Composable
internal fun InAppBrowser(
    initialUrl: String,
    onClose: () -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    var webUrl by remember { mutableStateOf(initialUrl) }
    var loading by remember { mutableStateOf(true) }
    var failedUrl by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val bgArgb = HmBackground.toArgb() // composable-scope palette read (factory lambda is not composable)
    // vc81: host bar shows the CURRENT validated navigation host, not the initial URL —
    // a redirect must never leave the origin of the page you didn't end up on in the chrome.
    var displayHost by remember {
        mutableStateOf(
            LinkPreviewRules.normalizeClickable(initialUrl)
                ?.let { runCatching { java.net.URI(it).host }.getOrNull() } ?: "Browser"
        )
    }

    BackHandler {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }
    // privacy: nothing survives closing the in-app browser
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                CookieManager.getInstance().apply { removeAllCookies(null); flush() }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(HmBackground)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(HmSurface)
                .clickable {
                    val w = webView
                    if (w != null && w.canGoBack()) w.goBack() else onClose()
                }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = HmTextPrimary,
                    modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(displayHost, color = HmTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(HmSurface)
                .clickable { onOpenExternal(webUrl) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.OpenInBrowser, "Open in browser", tint = HmTextPrimary,
                    modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(HmSurface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, "Close", tint = HmTextPrimary, modifier = Modifier.size(20.dp))
            }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                CircularProgressIndicator(color = HmLiveBlue, strokeWidth = 2.dp,
                    modifier = Modifier.fillMaxWidth())
            }
        }
        val failed = failedUrl
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(bgArgb)
                        settings.javaScriptEnabled = false
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                        isVerticalScrollBarEnabled = false
                        // vc81: deny third-party cookies for THIS WebView (per-view API —
                        // the global CookieManager.setAcceptCookie is deliberately untouched).
                        // First-party cookies remain cleared on close (DisposableEffect below).
                        runCatching {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView, request: WebResourceRequest,
                            ): Boolean {
                                val u = request.url.toString()
                                // http/https load inside the WebView; non-http(s)
                                // (file:, intent:, tel:, mailto:…) → blocked, no-op
                                // vc93: in-app browsing is user-initiated navigation —
                                // clickable policy (private/Tailscale hosts allowed),
                                // not the background-preview SSRF gate.
                                return LinkPreviewRules.normalizeClickable(u) == null
                            }
                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                loading = true
                                failedUrl = null // new navigation starts clean
                                // vc81: chrome + Open-in-external follow the ACTUAL validated
                                // http(s) navigation (incl. redirects), never the initial URL
                                val safe = url?.let { LinkPreviewRules.normalizeClickable(it) }
                                if (safe != null) {
                                    webUrl = safe
                                    runCatching { java.net.URI(safe).host }.getOrNull()
                                        ?.let { displayHost = it }
                                }
                            }
                            override fun onPageFinished(view: WebView, url: String?) {
                                loading = false
                                canGoBack = view.canGoBack()
                                // NOT cleared here: WebView fires onPageFinished AFTER
                                // onReceivedError, which would erase the error state
                            }
                            override fun onReceivedError(
                                view: WebView, request: WebResourceRequest, error: WebResourceError,
                            ) {
                                if (request.isForMainFrame) failedUrl = request.url.toString()
                            }
                        }
                        loadUrl(initialUrl)
                        webView = this
                    }
                },
            )
            // error card OVERLAYS the WebView (which stays composed, so Retry reloads
            // the failed URL in the SAME view instead of recreating it at initialUrl)
            if (failed != null) {
                Column(Modifier.fillMaxSize().background(HmBackground).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text("This page didn't load", color = HmTextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(displayHost, color = HmTextMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(20.dp))
                    TextButtonRow("Retry") { failedUrl = null; loading = true; webView?.loadUrl(failed) }
                    Spacer(Modifier.height(8.dp))
                    TextButtonRow("Open in browser") { onOpenExternal(failed) }
                }
            }
        }
    }
}

@Composable
private fun TextButtonRow(label: String, onClick: () -> Unit) {
    Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
        .background(HmSurface).clickable { onClick() }.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(label, color = HmLiveBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
