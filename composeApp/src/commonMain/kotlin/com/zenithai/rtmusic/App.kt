package com.zenithai.rtmusic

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
import com.zenithai.rtmusic.expect.PlatformBackHandler
import com.zenithai.rtmusic.ui.component.AppBottomNavigationBar
import com.zenithai.rtmusic.ui.component.BottomNavTab
import com.zenithai.rtmusic.ui.navigation.destination.AlbumDestination
import com.zenithai.rtmusic.ui.navigation.destination.ArtistDestination
import com.zenithai.rtmusic.ui.navigation.destination.HomeDestination
import com.zenithai.rtmusic.ui.navigation.destination.LibraryDestination
import com.zenithai.rtmusic.ui.navigation.destination.PlaylistDestination
import com.zenithai.rtmusic.ui.navigation.destination.SearchDestination
import com.zenithai.rtmusic.ui.navigation.graph.AppNavigationGraph
import com.zenithai.rtmusic.ui.screen.MiniPlayer
import com.zenithai.rtmusic.ui.screen.player.NowPlayingScreen
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import com.zenithai.rtmusic.ui.theme.AppTheme
import com.zenithai.rtmusic.viewModel.DeepLink
import com.zenithai.rtmusic.viewModel.SharedViewModel
import com.zenithai.rtmusic.viewModel.base.ToastEventBus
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
    analytics: AnalyticsTracker = koinInject(),
) {
    AppTheme {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        var showNowPlaying by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            analytics.logEvent(AnalyticsEvent.APP_OPEN)
            analytics.logEvent(AnalyticsEvent.SESSION_START)
        }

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

        // Close NowPlaying overlay on system back when it's visible
        PlatformBackHandler(enabled = showNowPlaying) {
            analytics.logEvent(AnalyticsEvent.NOW_PLAYING_CLOSE)
            showNowPlaying = false
        }

        Box {
            Scaffold(
                bottomBar = {
                    Column {
                        MiniPlayer(
                            onExpand = {
                                analytics.logEvent(AnalyticsEvent.MINI_PLAYER_EXPAND)
                                showNowPlaying = true
                            },
                        )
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
                NowPlayingScreen(onClose = {
                    analytics.logEvent(AnalyticsEvent.NOW_PLAYING_CLOSE)
                    showNowPlaying = false
                })
            }
        }
    }
}
