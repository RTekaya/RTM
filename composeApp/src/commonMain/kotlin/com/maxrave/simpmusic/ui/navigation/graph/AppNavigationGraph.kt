package com.maxrave.simpmusic.ui.navigation.graph

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.maxrave.simpmusic.ui.navigation.destination.AlbumDestination
import com.maxrave.simpmusic.ui.navigation.destination.ArtistDestination
import com.maxrave.simpmusic.ui.navigation.destination.DiscordLoginDestination
import com.maxrave.simpmusic.ui.navigation.destination.HomeDestination
import com.maxrave.simpmusic.ui.navigation.destination.LibraryDestination
import com.maxrave.simpmusic.ui.navigation.destination.LocalPlaylistDestination
import com.maxrave.simpmusic.ui.navigation.destination.LoginDestination
import com.maxrave.simpmusic.ui.navigation.destination.PlaylistDestination
import com.maxrave.simpmusic.ui.navigation.destination.SearchDestination
import com.maxrave.simpmusic.ui.navigation.destination.SettingsDestination
import com.maxrave.simpmusic.ui.navigation.destination.SpotifyImportDestination
import com.maxrave.simpmusic.ui.navigation.destination.SpotifyLoginDestination
import com.maxrave.simpmusic.ui.screen.AlbumScreen
import com.maxrave.simpmusic.ui.screen.ArtistScreen
import com.maxrave.simpmusic.ui.screen.LibraryScreen
import com.maxrave.simpmusic.ui.screen.LocalPlaylistScreen
import com.maxrave.simpmusic.ui.screen.PlaylistScreen
import com.maxrave.simpmusic.ui.screen.SearchScreen
import com.maxrave.simpmusic.ui.screen.SettingsScreen
import com.maxrave.simpmusic.ui.screen.home.HomeScreen
import com.maxrave.simpmusic.ui.screen.login.DiscordLoginScreen
import com.maxrave.simpmusic.ui.screen.login.LogInScreen
import com.maxrave.simpmusic.ui.screen.login.SpotifyImportScreen
import com.maxrave.simpmusic.ui.screen.login.SpotifyLoginScreen

/**
 * One [NavHost] hosting the three bottom-bar destinations directly plus the list-detail and
 * login sub-graphs. Still deferred: Notification/RecentlySongs/Mood/Podcast/MoreAlbums/
 * LibraryDynamicPlaylist/Analytics/Credit/Fullscreen — see the scope note in
 * [com.maxrave.simpmusic.ui.navigation.destination.Destinations].
 */
@Composable
fun AppNavigationGraph(
    innerPadding: PaddingValues,
    navController: NavHostController,
    startDestination: Any = HomeDestination,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.padding(innerPadding),
    ) {
        composable<HomeDestination> {
            HomeScreen(
                onAlbumClick = { browseId -> navController.navigate(AlbumDestination(browseId)) },
                onArtistClick = { channelId -> navController.navigate(ArtistDestination(channelId)) },
                onPlaylistClick = { id -> navController.navigate(PlaylistDestination(id)) },
            )
        }
        composable<SearchDestination> {
            SearchScreen()
        }
        composable<LibraryDestination> {
            LibraryScreen(
                onOpenPlaylist = { id -> navController.navigate(LocalPlaylistDestination(id)) },
                onOpenSettings = { navController.navigate(SettingsDestination) },
                onOpenSpotifyImport = { navController.navigate(SpotifyImportDestination) },
            )
        }
        composable<AlbumDestination> { entry ->
            val args = entry.toRoute<AlbumDestination>()
            AlbumScreen(browseId = args.browseId)
        }
        composable<ArtistDestination> { entry ->
            val args = entry.toRoute<ArtistDestination>()
            ArtistScreen(channelId = args.channelId)
        }
        composable<PlaylistDestination> { entry ->
            val args = entry.toRoute<PlaylistDestination>()
            PlaylistScreen(id = args.id)
        }
        composable<LocalPlaylistDestination> { entry ->
            val args = entry.toRoute<LocalPlaylistDestination>()
            LocalPlaylistScreen(id = args.id)
        }
        composable<SettingsDestination> {
            SettingsScreen(
                onOpenYouTubeLogin = { navController.navigate(LoginDestination) },
                onOpenSpotifyLogin = { navController.navigate(SpotifyLoginDestination) },
                onOpenDiscordLogin = { navController.navigate(DiscordLoginDestination) },
            )
        }
        composable<LoginDestination> {
            LogInScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<SpotifyLoginDestination> {
            SpotifyLoginScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<DiscordLoginDestination> {
            DiscordLoginScreen(onLoggedIn = { navController.popBackStack() })
        }
        composable<SpotifyImportDestination> {
            SpotifyImportScreen()
        }
    }
}
