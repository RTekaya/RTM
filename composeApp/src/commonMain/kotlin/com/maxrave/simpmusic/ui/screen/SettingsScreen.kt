package com.maxrave.simpmusic.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxrave.simpmusic.viewModel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
    onOpenYouTubeLogin: () -> Unit,
    onOpenSpotifyLogin: () -> Unit,
    onOpenDiscordLogin: () -> Unit,
    settingsViewModel: SettingsViewModel = koinViewModel(),
) {
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item { SectionHeader("Account") }
        item { SettingsLink("Sign in to YouTube Music", onOpenYouTubeLogin) }
        item { SettingsLink("Connect Spotify (lyrics & canvas)", onOpenSpotifyLogin) }
        item { SettingsLink("Connect Discord (Rich Presence)", onOpenDiscordLogin) }
        item { HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp)) }

        item { SectionHeader("Playback") }
        item {
            SettingsSwitch(
                "Normalize volume",
                uiState.normalizeVolume,
                settingsViewModel::setNormalizeVolume,
            )
        }
        item {
            SettingsSwitch(
                "Skip silence",
                uiState.skipSilent,
                settingsViewModel::setSkipSilent,
            )
        }
        item {
            SettingsSwitch(
                "Watch video instead of audio",
                uiState.watchVideoInsteadOfPlayingAudio,
                settingsViewModel::setWatchVideoInsteadOfPlayingAudio,
            )
        }
        item {
            SettingsSwitch(
                "Blur player background",
                uiState.blurPlayerBackground,
                settingsViewModel::setBlurPlayerBackground,
            )
        }
        item {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text("Crossfade duration: ${uiState.crossfadeDuration / 1000}s", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = uiState.crossfadeDuration.toFloat(),
                    onValueChange = { settingsViewModel.setCrossfadeDuration(it.toInt()) },
                    valueRange = 0f..12000f,
                )
            }
        }
        item { HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp)) }

        item { SectionHeader("Privacy & SponsorBlock") }
        item {
            SettingsSwitch(
                "SponsorBlock (skip sponsored segments)",
                uiState.sponsorBlockEnabled,
                settingsViewModel::setSponsorBlockEnabled,
            )
        }
        item {
            SettingsSwitch(
                "Explicit content",
                uiState.explicitContentEnabled,
                settingsViewModel::setExplicitContentEnabled,
            )
        }
        item {
            SettingsSwitch(
                "Save recent song & queue",
                uiState.saveRecentSongAndQueue,
                settingsViewModel::setSaveRecentSongAndQueue,
            )
        }
        item {
            SettingsSwitch(
                "Local listening analytics",
                uiState.localTrackingEnabled,
                settingsViewModel::setLocalTrackingEnabled,
            )
        }
        item { HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp)) }

        item { SectionHeader("AI lyric translation") }
        item {
            OutlinedTextField(
                value = uiState.aiProvider,
                onValueChange = settingsViewModel::setAiProvider,
                placeholder = { Text("gemini / openai / custom_openai") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        item {
            OutlinedTextField(
                value = uiState.aiApiKey,
                onValueChange = settingsViewModel::setAiApiKey,
                placeholder = { Text("API key") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        item { HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp)) }

        item { SectionHeader("Discord Rich Presence") }
        item {
            SettingsSwitch(
                "Show what I'm listening to on Discord",
                uiState.richPresenceEnabled,
                settingsViewModel::setRichPresenceEnabled,
            )
        }
        item { HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp)) }

        item { SectionHeader("Storage") }
        item {
            Text(
                text = "Cache limit: ${if (uiState.maxSongCacheSizeMb < 0) "Unlimited" else "${uiState.maxSongCacheSizeMb} MB"}",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        item {
            TextButton(onClick = { settingsViewModel.clearCache("playerCache") }) {
                Text("Clear playback cache")
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun SettingsSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsLink(
    label: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick) {
        Text(label)
    }
}
