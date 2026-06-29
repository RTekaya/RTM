package com.maxrave.simpmusic.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.maxrave.simpmusic.ui.component.PlayerControlLayout
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject

/**
 * Persistent overlay above the bottom nav bar — not a nav destination (17-navigation.md §3),
 * driven entirely by [SharedViewModel] so playback survives navigation. Tapping it expands the
 * full-screen now-playing overlay via [onExpand].
 */
@Composable
fun MiniPlayer(
    onExpand: () -> Unit,
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val nowPlaying by sharedViewModel.nowPlayingState.collectAsStateWithLifecycle()
    val controlState by sharedViewModel.controllerState.collectAsStateWithLifecycle()

    if (!nowPlaying.isNotEmpty()) return

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onExpand)
                .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = nowPlaying.mediaItem.metadata.artworkUri,
            contentDescription = nowPlaying.mediaItem.metadata.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = nowPlaying.mediaItem.metadata.title ?: "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = nowPlaying.mediaItem.metadata.artist ?: "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Box {
            PlayerControlLayout(
                controlState = controlState,
                onEvent = sharedViewModel::onUIEvent,
                iconSize = 24.dp,
                showShuffleRepeat = false,
            )
        }
    }
}
