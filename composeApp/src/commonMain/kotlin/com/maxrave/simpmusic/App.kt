package com.maxrave.simpmusic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.maxrave.simpmusic.ui.component.AppBottomNavigationBar
import com.maxrave.simpmusic.ui.component.BottomNavTab
import com.maxrave.simpmusic.ui.navigation.destination.AlbumDestination
import com.maxrave.simpmusic.ui.navigation.destination.ArtistDestination
import com.maxrave.simpmusic.ui.navigation.destination.HomeDestination
import com.maxrave.simpmusic.ui.navigation.destination.LibraryDestination
import com.maxrave.simpmusic.ui.navigation.destination.PlaylistDestination
import com.maxrave.simpmusic.ui.navigation.destination.SearchDestination
import com.maxrave.simpmusic.ui.navigation.graph.AppNavigationGraph
import com.maxrave.simpmusic.ui.screen.MiniPlayer
import com.maxrave.simpmusic.ui.screen.player.NowPlayingScreen
import com.maxrave.simpmusic.ui.theme.AppTheme
import com.maxrave.simpmusic.viewModel.DeepLink
import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.viewModel.base.ToastEventBus
import org.koin.compose.koinInject

/**
 * Root scaffold: bottom nav (Home/Search/Library) + persistent [MiniPlayer] overlay + the
 * now-playing screen as a full-screen overlay (NOT a nav destination — 17-navigation.md §3,
 * so playback survives navigation). Platform entry points (`MainActivity` on Android,
 * `runDesktopApp()` on Desktop, Milestone 10) boot Koin then compose this.
 */
@Composable
fun App(
    toastEventBus: ToastEventBus = koinInject(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    AppTheme {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        var showNowPlaying by remember { mutableStateOf(false) }

        LaunchedEffect(toastEventBus) {
            toastEventBus.events.collect { message -> snackbarHostState.showSnackbar(message) }
        }

        val deepLink by sharedViewModel.deepLink.collectAsStateWithLifecycle()
        LaunchedEffect(deepLink) {
            when (val link = deepLink) {
                is DeepLink.Album -> navController.navigate(AlbumDestination(link.browseId))
                is DeepLink.Artist -> navController.navigate(ArtistDestination(link.channelId))
                is DeepLink.Playlist -> navController.navigate(PlaylistDestination(link.playlistId))
                null -> return@LaunchedEffect
            }
            sharedViewModel.consumeDeepLink()
        }

        val currentEntry by navController.currentBackStackEntryAsState()
        val selectedTab =
            when {
                currentEntry?.destination?.hasRoute<SearchDestination>() == true -> BottomNavTab.Search
                currentEntry?.destination?.hasRoute<LibraryDestination>() == true -> BottomNavTab.Library
                else -> BottomNavTab.Home
            }

        Box {
            Scaffold(
                bottomBar = {
                    Column {
                        MiniPlayer(onExpand = { showNowPlaying = true })
                        AppBottomNavigationBar(
                            selected = selectedTab,
                            onSelect = { tab ->
                                val destination =
                                    when (tab) {
                                        BottomNavTab.Home -> HomeDestination
                                        BottomNavTab.Search -> SearchDestination
                                        BottomNavTab.Library -> LibraryDestination
                                    }
                                navController.navigate(destination) {
                                    popUpTo(HomeDestination) { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                AppNavigationGraph(innerPadding = innerPadding, navController = navController)
            }

            if (showNowPlaying) {
                NowPlayingScreen(onClose = { showNowPlaying = false })
            }
        }
    }
}
