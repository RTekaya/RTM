package com.zenithai.rtmusic.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxrave.common.Config
import com.maxrave.domain.data.entities.DownloadState
import com.maxrave.domain.data.model.browse.album.Track
import com.zenithai.rtmusic.ui.component.DownloadButton
import com.zenithai.rtmusic.viewModel.PlaylistViewModel
import com.zenithai.rtmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PlaylistScreen(
    id: String,
    onNavigateBack: () -> Unit = {},
    playlistViewModel: PlaylistViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val uiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val downloadTask by sharedViewModel.downloadTask.collectAsStateWithLifecycle()

    LaunchedEffect(id) { playlistViewModel.loadPlaylist(id) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        when {
            uiState.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
            )
            uiState.error != null -> Text(
                uiState.error ?: "",
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            uiState.playlist != null -> {
                val playlist = uiState.playlist!!
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        // Hero header with artwork + gradient
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                        ) {
                            AsyncImage(
                                model = playlist.thumbnails.lastOrNull()?.url,
                                contentDescription = playlist.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                            0.6f to MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                                            1f to MaterialTheme.colorScheme.background,
                                        )
                                    ),
                            )
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = androidx.compose.ui.graphics.Color.White,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(20.dp),
                            ) {
                                Text(
                                    text = playlist.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "${playlist.tracks.size} tracks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    itemsIndexed(playlist.tracks) { index, track ->
                        PlaylistTrackRow(
                            track = track,
                            trackNumber = index + 1,
                            downloadState = downloadTask[track.videoId] ?: DownloadState.STATE_NOT_DOWNLOADED,
                            onClick = {
                                sharedViewModel.playTrackList(
                                    tracks = playlist.tracks,
                                    index = index,
                                    type = Config.PLAYLIST_CLICK,
                                )
                            },
                            onDownload = { sharedViewModel.downloadTrack(track) },
                            onRemoveDownload = { sharedViewModel.removeDownload(track.videoId) },
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    track: Track,
    trackNumber: Int,
    downloadState: Int,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = trackNumber.toString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            track.artists?.firstOrNull()?.name?.let { artist ->
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DownloadButton(
            state = downloadState,
            onDownload = onDownload,
            onRemove = onRemoveDownload,
        )
    }
}
