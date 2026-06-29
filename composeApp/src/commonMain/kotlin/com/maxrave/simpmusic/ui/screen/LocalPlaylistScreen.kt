package com.maxrave.simpmusic.ui.screen

import androidx.compose.foundation.clickable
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
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.viewModel.LocalPlaylistViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun LocalPlaylistScreen(
    id: Long,
    localPlaylistViewModel: LocalPlaylistViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by localPlaylistViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(id) { localPlaylistViewModel.load(id) }

    if (uiState.isLoading && uiState.playlist == null) {
        CircularProgressIndicator()
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(modifier = Modifier.padding(16.dp)) {
                AsyncImage(
                    model = uiState.playlist?.thumbnail,
                    contentDescription = uiState.playlist?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().size(200.dp),
                )
                Text(text = uiState.playlist?.title ?: "", style = MaterialTheme.typography.headlineSmall)
                Text(text = "${uiState.tracks.size} songs", style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = {
                        uiState.tracks.firstOrNull()?.let {
                            sharedViewModel.loadMediaItemFromTrack(it.toTrack(), Config.PLAYLIST_CLICK)
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text("Play")
                }
            }
        }
        items(uiState.tracks) { song ->
            LocalPlaylistTrackRow(
                song = song,
                onClick = { sharedViewModel.loadMediaItemFromTrack(song.toTrack(), Config.PLAYLIST_CLICK) },
            )
        }
    }
}

@Composable
private fun LocalPlaylistTrackRow(
    song: SongEntity,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = song.thumbnails,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(text = song.title, style = MaterialTheme.typography.bodyLarge)
            Text(text = song.artistName?.joinToString(", ") ?: "", style = MaterialTheme.typography.bodySmall)
        }
    }
}
