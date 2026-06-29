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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxrave.common.Config
import com.maxrave.domain.data.model.searchResult.songs.SongsResult
import com.maxrave.domain.utils.connectArtists
import com.maxrave.domain.utils.toListName
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.viewModel.SearchViewModel
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchScreen(
    searchViewModel: SearchViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = uiState.query,
            onValueChange = {
                searchViewModel.onQueryChange(it)
                searchViewModel.search(it)
            },
            placeholder = { Text("Search songs, albums, artists...") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                uiState.error != null -> Text(uiState.error ?: "", modifier = Modifier.align(Alignment.Center))
                else ->
                    LazyColumn {
                        items(uiState.songs) { song ->
                            SongRow(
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
private fun SongRow(
    song: SongsResult,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
    ) {
        AsyncImage(
            model = song.thumbnails?.lastOrNull()?.url,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp),
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(text = song.title ?: "", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = song.artists?.toListName()?.connectArtists() ?: "",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
