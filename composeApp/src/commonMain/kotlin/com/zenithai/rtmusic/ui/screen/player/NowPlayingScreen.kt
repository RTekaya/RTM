package com.zenithai.rtmusic.ui.screen.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.maxrave.domain.data.entities.DownloadState
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.RepeatState
import com.maxrave.domain.utils.toTrack
import com.zenithai.rtmusic.ui.component.DownloadButton
import com.zenithai.rtmusic.viewModel.SharedViewModel
import org.koin.compose.koinInject

@Composable
fun NowPlayingScreen(
    onClose: () -> Unit,
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val nowPlaying by sharedViewModel.nowPlayingState.collectAsStateWithLifecycle()
    val controlState by sharedViewModel.controllerState.collectAsStateWithLifecycle()
    val timeline by sharedViewModel.timeline.collectAsStateWithLifecycle()
    val queueData by sharedViewModel.queueData.collectAsStateWithLifecycle()
    val currentIndex by sharedViewModel.currentSongIndex.collectAsStateWithLifecycle()
    val downloadTask by sharedViewModel.downloadTask.collectAsStateWithLifecycle()

    val npTrack = nowPlaying.track ?: nowPlaying.songEntity?.toTrack()
    val npVideoId = npTrack?.videoId
    val npDownloadState = (npVideoId?.let { downloadTask[it] })
        ?: nowPlaying.songEntity?.downloadState
        ?: DownloadState.STATE_NOT_DOWNLOADED

    var showQueue by remember { mutableStateOf(false) }

    val bg = MaterialTheme.colorScheme.background
    val onBg = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bg,
        contentColor = onBg,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                            bg,
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
            ) {
                // Top bar — close + "playing from" + queue toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Close",
                            modifier = Modifier.size(32.dp),
                            tint = onBg,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "PLAYING FROM LIBRARY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                letterSpacing = 1.8.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = muted,
                        )
                        Text(
                            text = nowPlaying.mediaItem.metadata.artist ?: "RTMusic",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { showQueue = !showQueue }) {
                        Icon(
                            imageVector = Icons.Filled.LibraryMusic,
                            contentDescription = if (showQueue) "Show artwork" else "Show queue",
                            modifier = Modifier.size(24.dp),
                            tint = if (showQueue) accent else onBg,
                        )
                    }
                }

                // Flexible middle area — shrinks so the controls below always stay on screen.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 16.dp),
                ) {
                    if (showQueue) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "Up next",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = muted,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(queueData?.data?.listTracks ?: emptyList()) { index, track ->
                                    QueueRow(
                                        track = track,
                                        isPlaying = index == currentIndex,
                                        accent = accent,
                                        onBg = onBg,
                                        muted = muted,
                                        onClick = { sharedViewModel.playMediaItemInQueue(index) },
                                    )
                                }
                            }
                        }
                    } else {
                        // Centered square artwork with rounded corners and subtle shadow/border
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val side = minOf(maxWidth, maxHeight)
                            Surface(
                                modifier = Modifier
                                    .size(side)
                                    .clip(RoundedCornerShape(24.dp)),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shadowElevation = 14.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            ) {
                                AsyncImage(
                                    model = nowPlaying.mediaItem.metadata.artworkUri,
                                    contentDescription = nowPlaying.mediaItem.metadata.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }

                // ===== Fixed controls block =====

                // Title + like & download
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nowPlaying.mediaItem.metadata.title ?: "",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = nowPlaying.mediaItem.metadata.artist ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (npTrack != null) {
                        DownloadButton(
                            state = npDownloadState,
                            onDownload = { sharedViewModel.downloadTrack(npTrack) },
                            onRemove = { npVideoId?.let { sharedViewModel.removeDownload(it) } },
                            iconSize = 26.dp,
                        )
                    }
                    IconButton(onClick = { sharedViewModel.toggleLike() }) {
                        Icon(
                            imageVector = if (controlState.isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (controlState.isLiked) "Unlike" else "Like",
                            tint = if (controlState.isLiked) accent else muted,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Progress slider
                Slider(
                    value = if (timeline.total > 0) timeline.current.toFloat() / timeline.total else 0f,
                    onValueChange = { fraction ->
                        sharedViewModel.onUIEvent(PlayerEvent.UpdateProgress(fraction * 100))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                )

                // Time labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatMs(timeline.current), style = MaterialTheme.typography.labelSmall, color = muted)
                    Text(formatMs(timeline.total), style = MaterialTheme.typography.labelSmall, color = muted)
                }

                Spacer(Modifier.height(14.dp))

                // Transport controls — inline with explicit tints, larger touch targets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { sharedViewModel.onUIEvent(PlayerEvent.Shuffle) }) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            modifier = Modifier.size(24.dp),
                            tint = if (controlState.isShuffle) accent else muted,
                        )
                    }
                    IconButton(onClick = { sharedViewModel.onUIEvent(PlayerEvent.Previous) }) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            modifier = Modifier.size(38.dp),
                            tint = onBg,
                        )
                    }
                    // Play / pause — glowing gradient circle
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(accent, secondaryAccent)
                                )
                            )
                            .clickable { sharedViewModel.onUIEvent(PlayerEvent.PlayPause) },
                    ) {
                        Icon(
                            imageVector = if (controlState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (controlState.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(34.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    IconButton(onClick = { sharedViewModel.onUIEvent(PlayerEvent.Next) }) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            modifier = Modifier.size(38.dp),
                            tint = onBg,
                        )
                    }
                    IconButton(onClick = { sharedViewModel.onUIEvent(PlayerEvent.Repeat) }) {
                        Icon(
                            imageVector = if (controlState.repeatState == RepeatState.One)
                                Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = "Repeat",
                            modifier = Modifier.size(24.dp),
                            tint = if (controlState.repeatState == RepeatState.None) muted else accent,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun QueueRow(
    track: Track,
    isPlaying: Boolean,
    accent: Color,
    onBg: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isPlaying) accent.copy(alpha = 0.15f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Normal),
                color = if (isPlaying) accent else onBg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            track.artists?.firstOrNull()?.name?.let { artist ->
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}
