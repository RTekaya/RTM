package com.maxrave.spotify

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess

class SpotifyApiException(
    val statusCode: Int,
    val retryAfterSeconds: Int? = null,
    val bodySnippet: String? = null,
) : Exception(
        "Spotify API error $statusCode" +
            (retryAfterSeconds?.let { " (retry after ${it}s)" } ?: "") +
            (bodySnippet?.let { ": $it" } ?: ""),
    )

suspend fun HttpResponse.requireSuccess(): HttpResponse {
    if (!status.isSuccess()) {
        val retryAfter = headers[HttpHeaders.RetryAfter]?.toIntOrNull()
        val snippet =
            runCatching { bodyAsText() }
                .getOrNull()
                ?.take(180)
        throw SpotifyApiException(status.value, retryAfter, snippet)
    }
    return this
}
