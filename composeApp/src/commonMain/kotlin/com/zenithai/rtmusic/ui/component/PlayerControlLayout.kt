package com.zenithai.rtmusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxrave.domain.mediaservice.handler.ControlState
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.RepeatState

@Composable
fun PlayerControlLayout(
    controlState: ControlState,
    onEvent: (PlayerEvent) -> Unit,
    iconSize: Dp = 28.dp,
    showShuffleRepeat: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showShuffleRepeat) {
            IconButton(onClick = { onEvent(PlayerEvent.Shuffle) }) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Shuffle",
                    modifier = Modifier.size(22.dp),
                    tint = if (controlState.isShuffle)
                        MaterialTheme.colorScheme.primary
                    else
                        LocalContentColor.current.copy(alpha = 0.45f),
                )
            }
        }
        IconButton(onClick = { onEvent(PlayerEvent.Previous) }) {
            Icon(
                Icons.Filled.SkipPrevious,
                contentDescription = "Previous",
                modifier = Modifier.size(iconSize),
            )
        }
        // Primary play/pause — filled circle background when prominent
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (showShuffleRepeat) 56.dp else 44.dp)
                .clip(CircleShape)
                .background(
                    if (showShuffleRepeat)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.primary.copy(alpha = 0f)
                ),
        ) {
            IconButton(onClick = { onEvent(PlayerEvent.PlayPause) }) {
                Icon(
                    imageVector = if (controlState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (controlState.isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(if (showShuffleRepeat) 30.dp else iconSize),
                    tint = if (showShuffleRepeat)
                        MaterialTheme.colorScheme.onPrimary
                    else
                        LocalContentColor.current,
                )
            }
        }
        IconButton(onClick = { onEvent(PlayerEvent.Next) }) {
            Icon(
                Icons.Filled.SkipNext,
                contentDescription = "Next",
                modifier = Modifier.size(iconSize),
            )
        }
        if (showShuffleRepeat) {
            IconButton(onClick = { onEvent(PlayerEvent.Repeat) }) {
                Icon(
                    imageVector = if (controlState.repeatState == RepeatState.One)
                        Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Repeat",
                    modifier = Modifier.size(22.dp),
                    tint = if (controlState.repeatState == RepeatState.None)
                        LocalContentColor.current.copy(alpha = 0.45f)
                    else
                        MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
