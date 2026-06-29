package com.maxrave.ktorext

import com.maxrave.ktorext.crypto.Hmac
import com.maxrave.ktorext.crypto.HmacUri
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// JVM-only: Hmac has no real implementation on iOS yet (see Hmac.ios.kt) — exercised
// here rather than commonTest so the iOS target isn't tripped by its TODO() stub.
class HmacTest {
    @Test
    fun hmacSignsAndValidatesASampleUri() {
        val hmac = Hmac("HmacSHA256", "test-secret")
        val uri = HmacUri.BASE_HMAC_URI + "/lyrics/sample"

        val (signature, timestamp) = hmac.getMacTimestampPair(uri)
        assertTrue(signature.isNotBlank())
        assertTrue(timestamp.isNotBlank())

        val data = "$timestamp$uri"
        assertEquals(signature, hmac.generateHmac(data))
        assertTrue(hmac.validateHmac(data, signature))
        assertTrue(hmac.isValidTimestamp(timestamp))
    }
}
