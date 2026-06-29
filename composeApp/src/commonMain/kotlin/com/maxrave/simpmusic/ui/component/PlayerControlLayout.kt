package com.maxrave.simpmusic.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxrave.domain.mediaservice.handler.ControlState
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.RepeatState

/**
 * The transport-controls cluster reused by [MiniPlayer] and `NowPlayingScreen` — mirrors
 * upstream's `PlayerControlLayout` (15-ui-components-and-theme.md §3).
 */
@Composable
fun PlayerControlLayout(
    controlState: ControlState,
    onEvent: (PlayerEvent) -> Unit,
    iconSize: androidx.compose.ui.unit.Dp = 28.dp,
    showShuffleRepeat: Boolean = true,
) {
    Row {
        if (showShuffleRepeat) {
            IconButton(onClick = { onEvent(PlayerEvent.Shuffle) }) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (controlState.isShuffle) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.5f),
                )
            }
        }
        IconButton(onClick = { onEvent(PlayerEvent.Previous) }) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(iconSize))
        }
        IconButton(onClick = { onEvent(PlayerEvent.PlayPause) }) {
            Icon(
                imageVector = if (controlState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (controlState.isPlaying) "Pause" else "Play",
                modifier = Modifier.size(iconSize),
            )
        }
        IconButton(onClick = { onEvent(PlayerEvent.Next) }) {
            Icon(Icons.Filled.SkipNext, contentDescription = "Next", modifier = Modifier.size(iconSize))
        }
        if (showShuffleRepeat) {
            IconButton(onClick = { onEvent(PlayerEvent.Repeat) }) {
                Icon(
                    imageVector = if (controlState.repeatState == RepeatState.One) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Repeat",
                    tint = if (controlState.repeatState == RepeatState.None) LocalContentColor.current.copy(alpha = 0.5f) else LocalContentColor.current,
                )
            }
        }
    }
}
