package com.zenithai.rtmusic.ui.screen.login

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxrave.common.Config
import com.zenithai.rtmusic.expect.ui.PlatformWebView
import com.zenithai.rtmusic.viewModel.LogInViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SpotifyLoginScreen(
    onLoggedIn: () -> Unit,
    logInViewModel: LogInViewModel = koinViewModel(),
) {
    val uiState by logInViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.loggedIn) {
        if (uiState.loggedIn) onLoggedIn()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlatformWebView(
            url = Config.SPOTIFY_LOG_IN_URL,
            onCookiesCaptured = logInViewModel::onSpotifyCookieCaptured,
            modifier = Modifier.fillMaxSize(),
            allowedHosts = setOf("spotify.com"),
        )
        if (uiState.loggedIn) {
            Text(text = "Spotify connected", modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}
