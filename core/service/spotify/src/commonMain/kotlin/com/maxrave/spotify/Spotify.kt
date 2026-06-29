package com.maxrave.spotify

import com.maxrave.spotify.auth.SpotifyAuth
import com.maxrave.spotify.model.response.spotify.CanvasResponse
import com.maxrave.spotify.model.response.spotify.ClientTokenResponse
import com.maxrave.spotify.model.response.spotify.PersonalTokenResponse
import com.maxrave.spotify.model.response.spotify.SpotifyLyricsResponse
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyEmbedResponse
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyPlaylistResponse
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyTracksPage
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyUserPlaylistsResponse
import com.maxrave.spotify.model.response.spotify.search.SpotifySearchResponse
import io.ktor.client.call.body
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.http
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class Spotify {
    private val spotifyClient = SpotifyClient()
    private val spotifyAuth = SpotifyAuth(spotifyClient)

    /**
     * Remove proxy for client
     */
    fun removeProxy() {
        spotifyClient.proxy = null
    }

    /**
     * Set the proxy for client
     */
    fun setProxy(
        isHttp: Boolean,
        host: String,
        port: Int,
    ) {
        val verifiedHost =
            if (!host.contains("http")) {
                "http://$host"
            } else {
                host
            }
        runCatching {
            if (isHttp) ProxyBuilder.http("$verifiedHost:$port") else ProxyBuilder.socks(verifiedHost, port)
        }.onSuccess {
            spotifyClient.proxy = it
        }.onFailure {
            it.printStackTrace()
        }
    }

    /**
     * Get personal token using the standard method
     */
    suspend fun getPersonalToken(spdc: String) =
        runCatching {
            spotifyClient.getSpotifyLyricsToken(spdc).body<PersonalTokenResponse>()
        }

    /**
     * Get personal token using the more reliable TOTP-based method
     * This should be used when the standard method fails
     */
    suspend fun getPersonalTokenWithTotp(spdc: String) = spotifyAuth.refreshToken(spdc)

    suspend fun getClientToken() =
        runCatching {
            spotifyClient
                .getSpotifyClientToken()
                .body<ClientTokenResponse>()
        }

    suspend fun searchSpotifyTrack(
        query: String,
        authToken: String,
        clientToken: String,
    ) = runCatching {
        spotifyClient
            .searchSpotifyTrack(query, authToken, clientToken)
            .body<SpotifySearchResponse>()
    }

    suspend fun getSpotifyLyrics(
        trackId: String,
        token: String,
        clientToken: String,
    ) = runCatching {
        spotifyClient
            .getSpotifyLyrics(
                token = token,
                clientToken = clientToken,
                trackId,
            ).body<SpotifyLyricsResponse>()
    }

    suspend fun getSpotifyCanvas(
        trackId: String,
        token: String,
        clientToken: String,
    ) = runCatching {
        spotifyClient.getSpotifyCanvas(trackId, token, clientToken).body<CanvasResponse>()
    }

    // ── Web API playlists (authenticated import) ──────────────────────────

    suspend fun getMyPlaylists(
        authToken: String,
        clientToken: String,
        offset: Int,
        limit: Int = 50,
    ): Result<SpotifyUserPlaylistsResponse> =
        runCatching {
            spotifyClient.getMyPlaylists(authToken, clientToken, offset, limit)
        }

    suspend fun getPlaylist(
        playlistId: String,
        authToken: String,
        clientToken: String,
    ): Result<SpotifyPlaylistResponse> =
        runCatching {
            spotifyClient.getPlaylist(playlistId, authToken, clientToken)
        }

    suspend fun getPlaylistTracks(
        playlistId: String,
        authToken: String,
        clientToken: String,
        offset: Int,
        limit: Int = 100,
    ): Result<SpotifyTracksPage> =
        runCatching {
            spotifyClient.getPlaylistTracks(playlistId, authToken, clientToken, offset, limit)
        }

    // ── Public embed (no auth) ─────────────────────────────────────────────

    private val embedJson =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    suspend fun getPublicPlaylist(playlistId: String): Result<SpotifyEmbedResponse.Entity> =
        runCatching {
            val html = spotifyClient.getPlaylistEmbed(playlistId).bodyAsText()
            val match =
                NEXT_DATA_REGEX.find(html)
                    ?: throw IllegalStateException("__NEXT_DATA__ not found in embed page")
            val nextData = embedJson.decodeFromString<SpotifyEmbedResponse>(match.groupValues[1])
            nextData.props?.pageProps?.state?.data?.entity
                ?: throw IllegalStateException("Playlist entity not found in embed page")
        }

    companion object {
        // Inline (?s) flag (DOTALL) instead of RegexOption.DOT_MATCHES_ALL, which isn't
        // available in Kotlin/Native's common Regex API.
        private val NEXT_DATA_REGEX =
            Regex(
                """(?s)<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
            )
    }
}