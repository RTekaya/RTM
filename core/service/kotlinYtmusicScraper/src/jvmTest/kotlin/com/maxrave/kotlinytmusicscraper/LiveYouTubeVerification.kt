package com.maxrave.kotlinytmusicscraper

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Manual, network-dependent verification against the real YouTube Music backend — this is the
 * Milestone 4 acceptance check from RECONSTRUCTION-ROADMAP.md ("a search query and a 'get
 * streaming URL for a videoId' call return parsed models against live YouTube").
 *
 * Deliberately NOT named with a Test or Tests suffix so Gradle's default test task doesn't pick it up (CI
 * shouldn't depend on live YouTube availability). Run explicitly:
 *   ./gradlew :kotlinYtmusicScraper:jvmTest --tests "com.maxrave.kotlinytmusicscraper.LiveYouTubeVerification"
 */
class LiveYouTubeVerification {
    @Test
    fun searchReturnsParsedResults() =
        runTest {
            val youtube = YouTube()
            val result = youtube.search("Never Gonna Give You Up", YouTube.SearchFilter.FILTER_SONG)
            val items = result.getOrThrow().items
            println("search() returned ${items.size} item(s); first = ${items.firstOrNull()}")
            assertTrue(items.isNotEmpty(), "Expected at least one search result")
        }

    @Test
    fun playerResolvesAPlayableStreamUrl() =
        runTest {
            val youtube = YouTube()
            // "Never Gonna Give You Up" - stable, never-removed test video.
            val result = youtube.player(videoId = "dQw4w9WgXcQ")
            val (_, playerResponse, mediaType) = result.getOrThrow()
            val streamUrl =
                playerResponse.streamingData
                    ?.let { it.formats.orEmpty() + it.adaptiveFormats }
                    ?.firstOrNull { it.url != null }
                    ?.url
            println("player() resolved mediaType=$mediaType streamUrl=$streamUrl")
            assertTrue(!streamUrl.isNullOrBlank(), "Expected a resolved, playable stream URL")
        }
}
