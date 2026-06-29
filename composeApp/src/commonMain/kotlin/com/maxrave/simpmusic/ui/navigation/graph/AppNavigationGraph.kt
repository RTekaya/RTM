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
import com.maxrave.simpmusic.ui.navigation.destination.HomeDestination
import com.maxrave.simpmusic.ui.navigation.destination.LibraryDestination
import com.maxrave.simpmusic.ui.navigation.destination.PlaylistDestination
import com.maxrave.simpmusic.ui.navigation.destination.SearchDestination
import com.maxrave.simpmusic.ui.screen.AlbumScreen
import com.maxrave.simpmusic.ui.screen.ArtistScreen
import com.maxrave.simpmusic.ui.screen.LibraryScreen
import com.maxrave.simpmusic.ui.screen.PlaylistScreen
import com.maxrave.simpmusic.ui.screen.SearchScreen
import com.maxrave.simpmusic.ui.screen.home.HomeScreen

/**
 * One [NavHost] hosting the three bottom-bar destinations directly plus the list-detail
 * sub-graph. Full home/library/login sub-graphs (Notification, Settings, LocalPlaylist, the
 * login flows, FullscreenDestination, ...) come with the milestones that build those screens —
 * see [com.maxrave.simpmusic.ui.navigation.destination.Destinations] for the scope note.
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
            LibraryScreen()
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
    }
}
