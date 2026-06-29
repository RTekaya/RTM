package com.maxrave.simpmusic.ui.screen.login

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
import com.maxrave.simpmusic.expect.ui.PlatformWebView
import com.maxrave.simpmusic.viewModel.LogInViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun LogInScreen(
    onLoggedIn: () -> Unit,
    logInViewModel: LogInViewModel = koinViewModel(),
) {
    val uiState by logInViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.loggedIn) {
        if (uiState.loggedIn) onLoggedIn()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlatformWebView(
            url = Config.LOG_IN_URL,
            onCookiesCaptured = logInViewModel::onYouTubeCookieCaptured,
            modifier = Modifier.fillMaxSize(),
        )
        if (uiState.loggedIn) {
            Text(text = "Signed in as ${uiState.accountName}", modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}
