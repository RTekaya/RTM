package com.maxrave.simpmusic.ui.screen.login

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxrave.simpmusic.viewModel.LogInViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DiscordLoginScreen(
    onLoggedIn: () -> Unit,
    logInViewModel: LogInViewModel = koinViewModel(),
) {
    val uiState by logInViewModel.uiState.collectAsStateWithLifecycle()
    var token by remember { mutableStateOf("") }

    LaunchedEffect(uiState.loggedIn) {
        if (uiState.loggedIn) onLoggedIn()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Paste your Discord token to enable Rich Presence (shows what you're listening to).")
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            placeholder = { Text("Discord token") },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Button(onClick = { logInViewModel.verifyAndSaveDiscordToken(token) }) {
            Text("Connect")
        }
        uiState.discordError?.let { Text(it) }
    }
}
