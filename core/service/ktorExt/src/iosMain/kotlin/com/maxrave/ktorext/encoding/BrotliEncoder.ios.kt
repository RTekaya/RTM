package com.maxrave.ktorext.encoding

import io.ktor.util.ContentEncoder
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import kotlin.coroutines.CoroutineContext

// Unimplemented upstream too (maxrave-dev/core, multiplatform branch). org.brotli:dec
// is JVM-only; an iOS actual needs a Kotlin/Native Brotli binding, which doesn't ship
// yet. Not a blocker today since no iOS app ships (see Hmac.ios.kt for the same caveat).
object BrotliEncoder : ContentEncoder {
    override val name: String
        get() = "br"

    override fun encode(
        source: ByteReadChannel,
        coroutineContext: CoroutineContext,
    ): ByteReadChannel {
        TODO("Not yet implemented")
    }

    override fun encode(
        source: ByteWriteChannel,
        coroutineContext: CoroutineContext,
    ): ByteWriteChannel {
        TODO("Not yet implemented")
    }

    override fun decode(
        source: ByteReadChannel,
        coroutineContext: CoroutineContext,
    ): ByteReadChannel {
        TODO("Not yet implemented")
    }
}

actual fun createBrotliEncoder(): ContentEncoder {
    TODO("Not yet implemented")
}
