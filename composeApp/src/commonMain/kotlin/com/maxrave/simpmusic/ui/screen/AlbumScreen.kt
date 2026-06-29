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
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.utils.connectArtists
import com.maxrave.domain.utils.toListName
import com.maxrave.simpmusic.viewModel.AlbumViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AlbumScreen(
    browseId: String,
    albumViewModel: AlbumViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by albumViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(browseId) { albumViewModel.loadAlbum(browseId) }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            uiState.error != null -> Text(uiState.error ?: "", modifier = Modifier.align(Alignment.Center))
            uiState.album != null -> {
                val album = uiState.album!!
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AsyncImage(
                                model = album.thumbnails?.lastOrNull()?.url,
                                contentDescription = album.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().size(200.dp),
                            )
                            Text(text = album.title, style = MaterialTheme.typography.headlineSmall)
                            Text(text = album.artists.toListName().connectArtists(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    items(album.tracks) { track ->
                        AlbumTrackRow(
                            track = track,
                            onClick = { sharedViewModel.loadMediaItemFromTrack(track, Config.ALBUM_CLICK) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumTrackRow(
    track: Track,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = track.title, style = MaterialTheme.typography.bodyLarge)
    }
}
