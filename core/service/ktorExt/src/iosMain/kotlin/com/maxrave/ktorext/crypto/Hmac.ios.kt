package com.maxrave.ktorext.crypto

// Unimplemented upstream too (maxrave-dev/core, multiplatform branch) — the iOS app
// isn't shipped yet (see reconstruction/00-overview.md §2.5), and this is the sole
// consumer-facing gap blocking it: SimpMusicLyricsClient (:lyricsService) needs a real
// HMAC-SHA256 here before iOS can sign lyrics insert/vote requests.
actual class Hmac actual constructor(algorithm: String, secretKey: String) {
    actual fun getMacTimestampPair(uri: String): Pair<String, String> {
        TODO("Not yet implemented")
    }

    actual fun generateHmac(data: String): String {
        TODO("Not yet implemented")
    }

    actual fun validateHmac(data: String, hmac: String): Boolean {
        TODO("Not yet implemented")
    }

    actual fun isValidTimestamp(timestamp: String): Boolean {
        TODO("Not yet implemented")
    }
}
