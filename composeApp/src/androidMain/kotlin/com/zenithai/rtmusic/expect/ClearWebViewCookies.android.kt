package com.zenithai.rtmusic.expect

import android.webkit.CookieManager

actual fun clearWebViewCookies() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
}
