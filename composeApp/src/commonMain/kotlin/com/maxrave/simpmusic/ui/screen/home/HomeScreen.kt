package com.maxrave.simpmusic.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxrave.common.Config
import com.maxrave.domain.data.model.home.Content
import com.maxrave.domain.data.model.home.HomeItem
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.viewModel.HomeViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    homeViewModel: HomeViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading && uiState.homeItems.isEmpty() -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            uiState.error != null && uiState.homeItems.isEmpty() -> {
                Text(
                    text = uiState.error ?: "Something went wrong",
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                )
            }

            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(uiState.homeItems) { homeItem ->
                        HomeItemRow(
                            homeItem = homeItem,
                            onContentClick = { content ->
                                val playlistId = content.playlistId
                                val browseId = content.browseId
                                when {
                                    content.videoId != null ->
                                        sharedViewModel.loadMediaItemFromTrack(content.toTrack(), Config.SONG_CLICK)

                                    // Home rows don't carry enough metadata here to tell album/artist/
                                    // playlist apart reliably; routing every other browseId row to
                                    // Album is a deliberate Milestone 7 simplification refined in M9.
                                    playlistId != null -> onPlaylistClick(playlistId)
                                    browseId != null -> onAlbumClick(browseId)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeItemRow(
    homeItem: HomeItem,
    onContentClick: (Content) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = homeItem.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(homeItem.contents.filterNotNull()) { content ->
                ContentThumbnail(content = content, onClick = { onContentClick(content) })
            }
        }
    }
}

@Composable
private fun ContentThumbnail(
    content: Content,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .size(width = 120.dp, height = 160.dp)
                .padding(4.dp)
                .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = content.thumbnails.lastOrNull()?.url,
            contentDescription = content.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().size(120.dp),
        )
        Text(
            text = content.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
