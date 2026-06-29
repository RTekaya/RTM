package com.maxrave.simpmusic.wear

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import coil3.compose.AsyncImage

/** Wear Compose Material UI: artwork, title/artist, position progress, transport controls. */
@Composable
fun WearApp(viewModel: WearMediaViewModel = viewModel()) {
    MaterialTheme {
        MediaControlScreen(
            state = viewModel.mediaState.collectAsState().value,
            onTogglePlayPause = viewModel::togglePlayPause,
            onNext = viewModel::next,
            onPrevious = viewModel::previous,
        )
    }
}

@Composable
fun MediaControlScreen(
    state: WearMediaState,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = state.progress,
                    modifier = Modifier.size(72.dp),
                )
                if (state.artworkUrl.isNotEmpty()) {
                    AsyncImage(
                        model = state.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp),
                    )
                }
            }

            Text(
                text = state.title.ifEmpty { "Not playing" },
                style = MaterialTheme.typography.title3,
                maxLines = 1,
            )
            Text(
                text = state.artist,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
            )

            Row {
                Button(onClick = onPrevious, colors = ButtonDefaults.secondaryButtonColors()) {
                    Text("⏮")
                }
                Button(onClick = onTogglePlayPause) {
                    Text(if (state.isPlaying) "⏸" else "▶")
                }
                Button(onClick = onNext, colors = ButtonDefaults.secondaryButtonColors()) {
                    Text("⏭")
                }
            }
        }
    }
}
