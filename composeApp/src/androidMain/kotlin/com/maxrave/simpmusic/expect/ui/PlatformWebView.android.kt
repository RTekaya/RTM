package com.maxrave.simpmusic.expect.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            CookieManager.getInstance().setAcceptCookie(true)
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient =
                    object : WebViewClient() {
                        override fun onPageFinished(
                            view: WebView?,
                            finishedUrl: String?,
                        ) {
                            super.onPageFinished(view, finishedUrl)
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
