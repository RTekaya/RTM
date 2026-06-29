package com.maxrave.simpmusic.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxrave.common.Config
import com.maxrave.domain.data.model.browse.artist.ResultSong
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.viewModel.ArtistViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ArtistScreen(
    channelId: String,
    artistViewModel: ArtistViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by artistViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(channelId) { artistViewModel.loadArtist(channelId) }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            uiState.error != null -> Text(uiState.error ?: "", modifier = Modifier.align(Alignment.Center))
            uiState.artist != null -> {
                val artist = uiState.artist!!
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AsyncImage(
                                model = artist.thumbnails?.lastOrNull()?.url,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().size(200.dp),
                            )
                            Text(text = artist.name, style = MaterialTheme.typography.headlineSmall)
                            Button(onClick = { artistViewModel.toggleFollow(channelId) }) {
                                Text(if (artist.subscribed == true) "Following" else "Follow")
                            }
                        }
                    }
                    items(artist.songs?.results.orEmpty()) { song ->
                        ArtistSongRow(
                            song = song,
                            onClick = { sharedViewModel.loadMediaItemFromTrack(song.toTrack(), Config.SONG_CLICK) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistSongRow(
    song: ResultSong,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = song.title, style = MaterialTheme.typography.bodyLarge)
    }
}
