package com.maxrave.simpmusic.di

import com.maxrave.simpmusic.viewModel.AlbumViewModel
import com.maxrave.simpmusic.viewModel.ArtistViewModel
import com.maxrave.simpmusic.viewModel.HomeViewModel
import com.maxrave.simpmusic.viewModel.PlaylistViewModel
import com.maxrave.simpmusic.viewModel.SearchViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.viewModel.base.ToastEventBus
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// SharedViewModel is `single` (not `viewModel`) — one playback state shared by every screen.
// Per-screen VMs are `viewModel { }` (new per screen). HomeViewModel/SearchViewModel/
// AlbumViewModel/ArtistViewModel/PlaylistViewModel cover Milestone 7's scope; the remaining 15
// feature VMs in 16-viewmodels-and-state.md §3 are added with the milestones that build their
// screens (8/9/10/11).
val viewModelModule =
    module {
        single { ToastEventBus() }
        single { SharedViewModel(get(), get()) }

        viewModel { HomeViewModel(get()) }
        viewModel { SearchViewModel(get()) }
        viewModel { AlbumViewModel(get()) }
        viewModel { ArtistViewModel(get()) }
        viewModel { PlaylistViewModel(get()) }
    }
