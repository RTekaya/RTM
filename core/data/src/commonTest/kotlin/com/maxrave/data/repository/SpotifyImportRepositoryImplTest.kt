package com.maxrave.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyImportRepositoryImplTest {
    @Test
    fun parsePlaylistId_spotifyUri_extractsId() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImportRepositoryImpl.parsePlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
    }

    @Test
    fun parsePlaylistId_openSpotifyUrl_extractsId() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImportRepositoryImpl.parsePlaylistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123"),
        )
    }

    @Test
    fun parsePlaylistId_openSpotifyUrlWithLocale_extractsId() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImportRepositoryImpl.parsePlaylistId("https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M"),
        )
    }

    @Test
    fun parsePlaylistId_rawId_returnsItself() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImportRepositoryImpl.parsePlaylistId("37i9dQZF1DXcBWIGoYBM5M"),
        )
    }

    @Test
    fun parsePlaylistId_tooShortRawId_returnsNull() {
        assertNull(SpotifyImportRepositoryImpl.parsePlaylistId("shortid"))
    }

    @Test
    fun parsePlaylistId_garbageInput_returnsNull() {
        assertNull(SpotifyImportRepositoryImpl.parsePlaylistId("not a playlist at all"))
    }

    @Test
    fun parsePlaylistId_albumUrl_returnsNull() {
        assertNull(SpotifyImportRepositoryImpl.parsePlaylistId("https://open.spotify.com/album/37i9dQZF1DXcBWIGoYBM5M"))
    }
}
