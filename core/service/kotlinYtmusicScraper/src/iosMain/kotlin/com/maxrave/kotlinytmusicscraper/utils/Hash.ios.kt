package com.maxrave.kotlinytmusicscraper.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA1
import platform.CoreCrypto.CC_SHA1_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

@OptIn(ExperimentalForeignApi::class)
actual fun sha1(str: String): String {
    val input = str.encodeToByteArray()
    val output = UByteArray(CC_SHA1_DIGEST_LENGTH)
    input.usePinned { inputPinned ->
        output.usePinned { outputPinned ->
            CC_SHA1(inputPinned.addressOf(0), input.size.convert(), outputPinned.addressOf(0))
        }
    }
    return output.toByteArray().toHex()
}

@OptIn(ExperimentalForeignApi::class)
actual fun sha256(str: String): String {
    val input = str.encodeToByteArray()
    val output = UByteArray(CC_SHA256_DIGEST_LENGTH)
    input.usePinned { inputPinned ->
        output.usePinned { outputPinned ->
            CC_SHA256(inputPinned.addressOf(0), input.size.convert(), outputPinned.addressOf(0))
        }
    }
    return output.toByteArray().toHex()
}
