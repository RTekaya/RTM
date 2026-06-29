package com.maxrave.data.di

import com.maxrave.data.repository.AccountRepositoryImpl
import com.maxrave.data.repository.AlbumRepositoryImpl
import com.maxrave.data.repository.AnalyticsRepositoryImpl
import com.maxrave.data.repository.ArtistRepositoryImpl
import com.maxrave.data.repository.HomeRepositoryImpl
import com.maxrave.data.repository.LocalPlaylistRepositoryImpl
import com.maxrave.data.repository.PlaylistRepositoryImpl
import com.maxrave.data.repository.PodcastRepositoryImpl
import com.maxrave.data.repository.SearchRepositoryImpl
import com.maxrave.data.repository.SongRepositoryImpl
import com.maxrave.data.repository.StreamRepositoryImpl
import com.maxrave.data.repository.UpdateRepositoryImpl
import com.maxrave.domain.repository.AccountRepository
import com.maxrave.domain.repository.AlbumRepository
import com.maxrave.domain.repository.AnalyticsRepository
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.PlaylistRepository
import com.maxrave.domain.repository.PodcastRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.domain.repository.UpdateRepository
import org.koin.dsl.module

// CommonRepository (needs Spotify+AiClient) and LyricsCanvasRepository (needs Spotify+
// SimpMusicLyricsClient) are bound once :spotify/:aiService/:lyricsService exist - Milestone 8.
// CacheRepository needs a real media-engine cache (:media3/:media-jvm) - Milestone 6/10.
// SpotifyImportRepository needs :spotify - Milestone 8.
val repositoryModule =
    module {
        single<AccountRepository>(createdAtStart = true) {
            AccountRepositoryImpl(get(), get())
        }

        single<AlbumRepository>(createdAtStart = true) {
            AlbumRepositoryImpl(get(), get())
        }

        single<ArtistRepository>(createdAtStart = true) {
            ArtistRepositoryImpl(get(), get())
        }

        single<HomeRepository>(createdAtStart = true) {
            HomeRepositoryImpl(get(), get())
        }

        single<LocalPlaylistRepository>(createdAtStart = true) {
            LocalPlaylistRepositoryImpl(get(), get())
        }

        single<PlaylistRepository>(createdAtStart = true) {
            PlaylistRepositoryImpl(get(), get(), get())
        }

        single<PodcastRepository>(createdAtStart = true) {
            PodcastRepositoryImpl(get(), get())
        }

        single<SearchRepository>(createdAtStart = true) {
            SearchRepositoryImpl(get(), get())
        }

        single<SongRepository>(createdAtStart = true) {
            SongRepositoryImpl(get(), get(), get())
        }

        single<StreamRepository>(createdAtStart = true) {
            StreamRepositoryImpl(get(), get())
        }

        single<UpdateRepository>(createdAtStart = true) {
            UpdateRepositoryImpl(get())
        }

        single<AnalyticsRepository>(createdAtStart = true) {
            AnalyticsRepositoryImpl(get())
        }
    }
