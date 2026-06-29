package com.maxrave.simpmusic.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// Full Library (liked songs, followed artists, local/dynamic playlists, downloads, YT Music
// sync) is Milestone 9 scope. This placeholder keeps the bottom-nav UX coherent for Milestone 7.
@Composable
fun LibraryScreen() {
    Box(modifier = Modifier.fillMaxSize()) {
        Text(text = "Library — coming in Milestone 9", modifier = Modifier.align(Alignment.Center))
    }
}
