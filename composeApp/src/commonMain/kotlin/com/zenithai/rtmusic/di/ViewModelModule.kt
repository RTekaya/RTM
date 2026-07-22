package com.zenithai.rtmusic.di

import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import com.zenithai.rtmusic.expect.analytics.createAnalyticsTracker
import com.zenithai.rtmusic.viewModel.AlbumViewModel
import com.zenithai.rtmusic.viewModel.ArtistViewModel
import com.zenithai.rtmusic.viewModel.HomeViewModel
import com.zenithai.rtmusic.viewModel.LibraryViewModel
import com.zenithai.rtmusic.viewModel.LocalPlaylistViewModel
import com.zenithai.rtmusic.viewModel.LogInViewModel
import com.zenithai.rtmusic.viewModel.PlaylistViewModel
import com.zenithai.rtmusic.viewModel.SearchViewModel
import com.zenithai.rtmusic.viewModel.SettingsViewModel
import com.zenithai.rtmusic.viewModel.SharedViewModel
import com.zenithai.rtmusic.viewModel.SpotifyImportViewModel
import com.zenithai.rtmusic.viewModel.base.ToastEventBus
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// SharedViewModel is `single` (not `viewModel`) — one playback state shared by every screen.
// Per-screen VMs are `viewModel { }` (new per screen). The remaining feature VMs in
// 16-viewmodels-and-state.md §3 not listed here (Mood/Notification/RecentlySongs/Analytics/
// LibraryDynamicPlaylist/Podcast/MoreAlbums/NowPlayingBottomSheet) land with the milestones that
// build those screens.
val viewModelModule =
    module {
        single { ToastEventBus() }
        single<AnalyticsTracker> { createAnalyticsTracker() }
        single { SharedViewModel(get(), get()) }

        viewModel { HomeViewModel(get(), get()) }
        viewModel { SearchViewModel(get()) }
        viewModel { AlbumViewModel(get()) }
        viewModel { ArtistViewModel(get()) }
        viewModel { PlaylistViewModel(get()) }
        viewModel { LibraryViewModel(get(), get(), get()) }
        viewModel { LocalPlaylistViewModel(get(), get()) }
        viewModel { SettingsViewModel(get(), get(), get()) }
        viewModel { LogInViewModel(get(), get()) }
        viewModel { SpotifyImportViewModel(get()) }
    }
