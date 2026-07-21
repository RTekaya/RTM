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

// Google's own sign-in/2FA/security-challenge flow can hop across several subdomains of these
// two registrable domains; anything outside them is treated as a phishing-style redirect and
// blocked (see PlatformWebView's allowedHosts hardening).
private val YOUTUBE_LOGIN_ALLOWED_HOSTS = setOf("google.com", "youtube.com")

/** Extracts the host from a URL string without java.net.URI (that's JVM-only, this is commonMain). */
private fun hostOf(url: String): String? {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = url)
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
    return host.ifEmpty { null }
}

@Composable
fun LogInScreen(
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
            url = Config.LOG_IN_URL,
            onCookiesCaptured = logInViewModel::onYouTubeCookieCaptured,
            modifier = Modifier.fillMaxSize(),
            allowedHosts = YOUTUBE_LOGIN_ALLOWED_HOSTS,
            onUrlChanged = { url -> currentHost = hostOf(url) },
        )
        // A real, live host indicator so signing in doesn't require blindly trusting an
        // address-bar-less embedded browser — the user can verify they're actually on a
        // google.com domain before entering credentials.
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
                text = currentHost ?: "accounts.google.com",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (uiState.loggedIn) {
            Text(text = "Signed in as ${uiState.accountName}", modifier = Modifier.align(Alignment.Center))
        }
    }
}
