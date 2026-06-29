package com.maxrave.spotify.model.response.spotify.playlist

import kotlinx.serialization.Serializable

@Serializable
data class SpotifyEmbedResponse(
    val props: Props? = null,
) {
    @Serializable
    data class Props(
        val pageProps: PageProps? = null,
    )

    @Serializable
    data class PageProps(
        val state: State? = null,
    )

    @Serializable
    data class State(
        val data: Data? = null,
    )

    @Serializable
    data class Data(
        val entity: Entity? = null,
    )

    @Serializable
    data class Entity(
        val name: String? = null,
        val title: String? = null,
        val coverArt: CoverArt? = null,
        val trackList: List<EmbedTrack>? = null,
    )

    @Serializable
    data class CoverArt(
        val sources: List<ImageSource>? = null,
    )

    @Serializable
    data class ImageSource(
        val url: String? = null,
    )

    @Serializable
    data class EmbedTrack(
        val uri: String? = null,
        val title: String? = null,
        val subtitle: String? = null,
        val duration: Long? = null,
        val isExplicit: Boolean? = null,
    )
}
