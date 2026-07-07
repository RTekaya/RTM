package com.maxrave.data.parser

import com.maxrave.kotlinytmusicscraper.models.BrowseEndpoint
import com.maxrave.kotlinytmusicscraper.models.NavigationEndpoint
import com.maxrave.kotlinytmusicscraper.models.Run
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Regression tests for parseSongArtistsRuns — the v1.7.1 "-1" bug: an unlinked artist run
 * plus a viewString shorter than 5 chars made removeRange(0..4) throw
 * NegativeArraySizeException("-1"), surfacing as a blank screen showing "-1" whenever a
 * Home chart/playlist card was opened.
 */
class HomeParserTest {
    private fun linkedRun(
        name: String,
        browseId: String,
    ) = Run(text = name, navigationEndpoint = NavigationEndpoint(browseEndpoint = BrowseEndpoint(browseId = browseId)))

    private fun plainRun(text: String) = Run(text = text, navigationEndpoint = null)

    @Test
    fun shortViewString_unlinkedArtist_doesNotCrash() {
        // "View" (4 chars) is what the app shipped before v1.7.1 — must parse, not throw.
        val artists =
            parseSongArtistsRuns(
                runs = listOf(plainRun("Kevin Gates, Rylo Rodriguez, & Lil Baby")),
                viewString = "View",
            )
        assertEquals(1, artists.size)
        assertEquals("Kevin Gates, Rylo Rodriguez, & Lil Baby", artists[0].name)
        assertNull(artists[0].id)
    }

    @Test
    fun upstreamViewString_filtersViewCountRun() {
        // Upstream-shaped "%1$s views" strips to "views" and drops view-count runs.
        val artists =
            parseSongArtistsRuns(
                runs =
                    listOf(
                        linkedRun("Pooh Shiesty", "UCHP-7P6ChK4-jiFoz62RcUg"),
                        plainRun(" • "),
                        plainRun("1.2M views"),
                    ),
                viewString = "%1\$s views",
            )
        assertEquals(1, artists.size)
        assertEquals("Pooh Shiesty", artists[0].name)
        assertEquals("UCHP-7P6ChK4-jiFoz62RcUg", artists[0].id)
    }

    @Test
    fun linkedArtists_separatedRuns_allParsed() {
        val artists =
            parseSongArtistsRuns(
                runs =
                    listOf(
                        linkedRun("Pooh Shiesty", "UCHP-7P6ChK4-jiFoz62RcUg"),
                        plainRun(" & "),
                        linkedRun("GloRilla", "UCiXhCjTprNP0nuQJ9UsLWeg"),
                    ),
                viewString = "%1\$s views",
            )
        assertEquals(listOf("Pooh Shiesty", "GloRilla"), artists.map { it.name })
    }

    @Test
    fun evenSizedRuns_doesNotIndexPastEnd() {
        // 2 runs → the old loop bound (0..size/2) read runs[2] and threw IndexOutOfBounds.
        val artists =
            parseSongArtistsRuns(
                runs =
                    listOf(
                        linkedRun("Beyoncé", "UCoPQ_TWm8JZ5nJv4a5BzSWA"),
                        plainRun(" • "),
                    ),
                viewString = "%1\$s views",
            )
        assertEquals(1, artists.size)
        assertEquals("Beyoncé", artists[0].name)
    }
}
