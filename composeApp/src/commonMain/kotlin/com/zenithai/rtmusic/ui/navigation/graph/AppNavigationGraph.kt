package com.zenithai.rtmusic.ui.navigation.graph

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import com.zenithai.rtmusic.ui.navigation.destination.AlbumDestination
import com.zenithai.rtmusic.ui.navigation.destination.ArtistDestination
import com.zenithai.rtmusic.ui.navigation.destination.DiscordLoginDestination
import com.zenithai.rtmusic.ui.navigation.destination.HomeDestination
import com.zenithai.rtmusic.ui.navigation.destination.LibraryDestination
import com.zenithai.rtmusic.ui.navigation.destination.LocalPlaylistDestination
import com.zenithai.rtmusic.ui.navigation.destination.LoginDestination
import com.zenithai.rtmusic.ui.navigation.destination.PlaylistDestination
import com.zenithai.rtmusic.ui.navigation.destination.SearchDestination
import com.zenithai.rtmusic.ui.navigation.destination.SettingsDestination
import com.zenithai.rtmusic.ui.navigation.destination.SpotifyImportDestination
import com.zenithai.rtmusic.ui.navigation.destination.SpotifyLoginDestination
import com.zenithai.rtmusic.ui.screen.AlbumScreen
import com.zenithai.rtmusic.ui.screen.ArtistScreen
import com.zenithai.rtmusic.ui.screen.LibraryScreen
import com.zenithai.rtmusic.ui.screen.LocalPlaylistScreen
import com.zenithai.rtmusic.ui.screen.PlaylistScreen
import com.zenithai.rtmusic.ui.screen.SearchScreen
import com.zenithai.rtmusic.ui.screen.SettingsScreen
import com.zenithai.rtmusic.ui.screen.home.HomeScreen
import com.zenithai.rtmusic.ui.screen.login.DiscordLoginScreen
import com.zenithai.rtmusic.ui.screen.login.LogInScreen
import com.zenithai.rtmusic.ui.screen.login.SpotifyImportScreen
import com.zenithai.rtmusic.ui.screen.login.SpotifyLoginScreen
import org.koin.compose.koinInject

/** Fires [eventName] exactly once per time this composable enters composition (i.e. per screen visit). */
@Composable
private fun TrackScreenView(
    eventName: String,
    analytics: AnalyticsTracker = koinInject(),
) {
    LaunchedEffect(eventName) {
        analytics.logEvent(eventName)
    }
}

/**
 * One [NavHost] hosting the three bottom-bar destinations directly plus the list-detail and
 * login sub-graphs. Still deferred: Notification/RecentlySongs/Mood/Podcast/MoreAlbums/
 * LibraryDynamicPlaylist/Analytics/Credit/Fullscreen — see the scope note in
 * [com.zenithai.rtmusic.ui.navigation.destination.Destinations].
 *
 * Every destination logs a `screen_view_*` event exactly once per visit via [TrackScreenView] —
 * this is the single place all screen-view analytics are wired, rather than scattering them
 * across each screen's ViewModel.
 */
@Composable
fun AppNavigationGraph(
    innerPadding: PaddingValues,
    navController: NavHostController,
    startDestination: Any = HomeDestination,
    analytics: AnalyticsTracker = koinInject(),
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.padding(innerPadding),
    ) {
        composable<HomeDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_HOME)
            HomeScreen(
                onAlbumClick = { browseId ->
                    analytics.logEvent(AnalyticsEvent.HOME_ALBUM_CLICK, mapOf("browse_id" to browseId))
                    navController.navigate(AlbumDestination(browseId))
                },
                onArtistClick = { channelId ->
                    analytics.logEvent(AnalyticsEvent.HOME_ARTIST_CLICK, mapOf("channel_id" to channelId))
                    navController.navigate(ArtistDestination(channelId))
                },
                onPlaylistClick = { id ->
                    analytics.logEvent(AnalyticsEvent.HOME_PLAYLIST_CLICK, mapOf("playlist_id" to id))
                    navController.navigate(PlaylistDestination(id))
                },
            )
        }
        composable<SearchDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_SEARCH)
            SearchScreen()
        }
        composable<LibraryDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_LIBRARY)
            LibraryScreen(
                onOpenPlaylist = { id ->
                    analytics.logEvent(AnalyticsEvent.LIBRARY_OPEN_LOCAL_PLAYLIST, mapOf("playlist_id" to id))
                    navController.navigate(LocalPlaylistDestination(id))
                },
                onOpenSettings = {
                    analytics.logEvent(AnalyticsEvent.LIBRARY_OPEN_SETTINGS)
                    navController.navigate(SettingsDestination)
                },
                onOpenSpotifyImport = {
                    analytics.logEvent(AnalyticsEvent.LIBRARY_OPEN_SPOTIFY_IMPORT)
                    navController.navigate(SpotifyImportDestination)
                },
            )
        }
        composable<AlbumDestination> { entry ->
            val args = entry.toRoute<AlbumDestination>()
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_ALBUM)
            AlbumScreen(
                browseId = args.browseId,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<ArtistDestination> { entry ->
            val args = entry.toRoute<ArtistDestination>()
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_ARTIST)
            ArtistScreen(
                channelId = args.channelId,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<PlaylistDestination> { entry ->
            val args = entry.toRoute<PlaylistDestination>()
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_PLAYLIST)
            PlaylistScreen(
                id = args.id,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<LocalPlaylistDestination> { entry ->
            val args = entry.toRoute<LocalPlaylistDestination>()
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_LOCAL_PLAYLIST)
            LocalPlaylistScreen(
                id = args.id,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<SettingsDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_SETTINGS)
            SettingsScreen(
                onOpenYouTubeLogin = { navController.navigate(LoginDestination) },
                onOpenSpotifyLogin = { navController.navigate(SpotifyLoginDestination) },
                onOpenDiscordLogin = { navController.navigate(DiscordLoginDestination) },
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<LoginDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_LOGIN_YOUTUBE)
            LogInScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<SpotifyLoginDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_LOGIN_SPOTIFY)
            SpotifyLoginScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<DiscordLoginDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_LOGIN_DISCORD)
            DiscordLoginScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<SpotifyImportDestination> {
            TrackScreenView(AnalyticsEvent.SCREEN_VIEW_SPOTIFY_IMPORT)
            SpotifyImportScreen()
        }
    }
}
