package com.maxrave.simpmusic.ui.screen.login

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxrave.domain.data.model.spotify.SpotifyImportProgress
import com.maxrave.simpmusic.viewModel.SpotifyImportViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SpotifyImportScreen(spotifyImportViewModel: SpotifyImportViewModel = koinViewModel()) {
    val progress by spotifyImportViewModel.progress.collectAsStateWithLifecycle()
    var urlOrId by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Paste a public Spotify playlist link to import it into a local playlist.")
        OutlinedTextField(
            value = urlOrId,
            onValueChange = { urlOrId = it },
            placeholder = { Text("https://open.spotify.com/playlist/...") },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Button(onClick = { spotifyImportViewModel.importPublicPlaylist(urlOrId) }) {
            Text("Import")
        }

        when (val p = progress) {
            null -> {}
            SpotifyImportProgress.Initializing -> CircularProgressIndicator()
            is SpotifyImportProgress.FetchingTracks -> Text("Fetching ${p.playlistName}: ${p.fetched}/${p.total}")
            is SpotifyImportProgress.Matching -> Text("Matching ${p.playlistName}: ${p.processed}/${p.total} (${p.matched} matched)")
            is SpotifyImportProgress.Completed -> Text("Imported \"${p.playlistName}\" - ${p.matched}/${p.total} songs matched")
            is SpotifyImportProgress.Failed -> Text("Import failed: ${p.error} ${p.message ?: ""}")
        }
    }
}
