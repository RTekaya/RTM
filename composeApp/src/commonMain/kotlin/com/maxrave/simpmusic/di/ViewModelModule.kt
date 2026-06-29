package com.maxrave.simpmusic.di

import com.maxrave.simpmusic.viewModel.AlbumViewModel
import com.maxrave.simpmusic.viewModel.ArtistViewModel
import com.maxrave.simpmusic.viewModel.HomeViewModel
import com.maxrave.simpmusic.viewModel.LibraryViewModel
import com.maxrave.simpmusic.viewModel.LocalPlaylistViewModel
import com.maxrave.simpmusic.viewModel.LogInViewModel
import com.maxrave.simpmusic.viewModel.PlaylistViewModel
import com.maxrave.simpmusic.viewModel.SearchViewModel
import com.maxrave.simpmusic.viewModel.SettingsViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.viewModel.SpotifyImportViewModel
import com.maxrave.simpmusic.viewModel.base.ToastEventBus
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
        single { SharedViewModel(get(), get()) }

        viewModel { HomeViewModel(get()) }
        viewModel { SearchViewModel(get()) }
        viewModel { AlbumViewModel(get()) }
        viewModel { ArtistViewModel(get()) }
        viewModel { PlaylistViewModel(get()) }
        viewModel { LibraryViewModel(get(), get()) }
        viewModel { LocalPlaylistViewModel(get()) }
        viewModel { SettingsViewModel(get(), get()) }
        viewModel { LogInViewModel(get(), get()) }
        viewModel { SpotifyImportViewModel(get()) }
    }
