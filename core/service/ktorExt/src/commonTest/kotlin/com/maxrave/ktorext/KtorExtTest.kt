package com.maxrave.ktorext

import io.ktor.client.HttpClient
import kotlin.test.Test

class KtorExtTest {
    @Test
    fun httpClientBuildsWithPlatformEngine() {
        val client = HttpClient(getEngine())
        client.close()
    }
}
