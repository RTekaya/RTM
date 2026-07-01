package com.zenithai.rtmusic.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxrave.domain.data.entities.DownloadState

/**
 * A three-state download control:
 * - not downloaded  → download icon, tap starts the download
 * - preparing/downloading → spinner
 * - downloaded → "downloaded" icon (primary), tap removes the download (use case 4)
 */
@Composable
fun DownloadButton(
    state: Int,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 22.dp,
) {
    when (state) {
        DownloadState.STATE_DOWNLOADED -> {
            IconButton(onClick = onRemove, modifier = modifier) {
                Icon(
                    imageVector = Icons.Filled.DownloadDone,
                    contentDescription = "Remove download",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(iconSize),
                )
            }
        }

        DownloadState.STATE_PREPARING, DownloadState.STATE_DOWNLOADING -> {
            Box(
                modifier = modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(iconSize - 2.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        else -> {
            IconButton(onClick = onDownload, modifier = modifier) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Download",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
