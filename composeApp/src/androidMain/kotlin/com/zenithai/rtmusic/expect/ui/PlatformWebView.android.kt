package com.zenithai.rtmusic.expect.ui

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewFeature

/** True if [host] is exactly one of [allowedHosts] or a subdomain of one of them. */
private fun isHostAllowed(
    host: String?,
    allowedHosts: Set<String>,
): Boolean {
    if (allowedHosts.isEmpty()) return true
    if (host.isNullOrEmpty()) return false
    return allowedHosts.any { allowed -> host == allowed || host.endsWith(".$allowed") }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier,
    allowedHosts: Set<String>,
    onUrlChanged: (String) -> Unit,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            CookieManager.getInstance().setAcceptCookie(true)
            // Drop any stale session from a previous login attempt for a different account
            // before starting a fresh one.
            CookieManager.getInstance().removeSessionCookies(null)
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // Hardening: this is a real sign-in page, not general content, so keep the
                // attack surface as small as possible.
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.saveFormData = false
                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                    WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                }
                webViewClient =
                    object : WebViewClientCompat() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            // Block navigation away from the known-safe login domains instead of
                            // silently following a redirect to an attacker-controlled host.
                            return !isHostAllowed(request.url.host, allowedHosts)
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler,
                            error: SslError?,
                        ) {
                            // Never proceed past a TLS error on a sign-in page.
                            handler.cancel()
                        }

                        override fun onSafeBrowsingHit(
                            view: WebView,
                            request: WebResourceRequest,
                            threatType: Int,
                            callback: SafeBrowsingResponseCompat,
                        ) {
                            callback.backToSafety(true)
                        }

                        override fun onPageFinished(
                            view: WebView?,
                            finishedUrl: String?,
                        ) {
                            super.onPageFinished(view, finishedUrl)
                            if (finishedUrl != null) onUrlChanged(finishedUrl)
                            val cookies = CookieManager.getInstance().getCookie(finishedUrl ?: url)
                            if (!cookies.isNullOrEmpty()) {
                                onCookiesCaptured(cookies)
                            }
                        }
                    }
                loadUrl(url)
            }
        },
    )
}
