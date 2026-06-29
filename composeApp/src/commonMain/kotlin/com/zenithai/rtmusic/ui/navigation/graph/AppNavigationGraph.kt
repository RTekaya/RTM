package com.zenithai.rtmusic.ui.navigation.graph

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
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

/**
 * One [NavHost] hosting the three bottom-bar destinations directly plus the list-detail and
 * login sub-graphs. Still deferred: Notification/RecentlySongs/Mood/Podcast/MoreAlbums/
 * LibraryDynamicPlaylist/Analytics/Credit/Fullscreen — see the scope note in
 * [com.zenithai.rtmusic.ui.navigation.destination.Destinations].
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
