package com.zenithai.rtmusic.ui.screen.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxrave.common.Config
import com.zenithai.rtmusic.expect.ui.PlatformWebView
import com.zenithai.rtmusic.viewModel.LogInViewModel
import org.koin.compose.viewmodel.koinViewModel

// Mirrors LogInScreen's YOUTUBE_LOGIN_ALLOWED_HOSTS — Spotify's own login flow only ever needs
// to stay on spotify.com and its subdomains.
private val SPOTIFY_LOGIN_ALLOWED_HOSTS = setOf("spotify.com")

/** Extracts the host from a URL string without java.net.URI (that's JVM-only, this is commonMain). */
private fun hostOf(url: String): String? {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = url)
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
    return host.ifEmpty { null }
}

@Composable
fun SpotifyLoginScreen(
    onLoggedIn: () -> Unit,
    logInViewModel: LogInViewModel = koinViewModel(),
) {
    val uiState by logInViewModel.uiState.collectAsStateWithLifecycle()
    var currentHost by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.loggedIn) {
        if (uiState.loggedIn) onLoggedIn()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlatformWebView(
            url = Config.SPOTIFY_LOG_IN_URL,
            onCookiesCaptured = logInViewModel::onSpotifyCookieCaptured,
            modifier = Modifier.fillMaxSize(),
            allowedHosts = SPOTIFY_LOGIN_ALLOWED_HOSTS,
            onUrlChanged = { url -> currentHost = hostOf(url) },
        )
        // Same live host indicator as LogInScreen — the user can verify they're actually on a
        // spotify.com domain before entering credentials.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(
                text = currentHost ?: "accounts.spotify.com",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (uiState.loggedIn) {
            Text(text = "Spotify connected", modifier = Modifier.align(Alignment.Center))
        }
    }
}
