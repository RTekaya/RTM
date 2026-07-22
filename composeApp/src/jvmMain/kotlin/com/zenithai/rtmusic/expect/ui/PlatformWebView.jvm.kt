package com.zenithai.rtmusic.expect.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maxrave.logger.Logger
import java.awt.Desktop
import java.net.URI

// Desktop has no embedded browser (01-features.md §10: "Desktop login: no WebView — manual
// cookie paste, guided by blog post"). A from-scratch embedded browser was considered
// (19-platform-abstraction.md suggests KCEF/JCEF) but dropped: Google's login page actively
// blocks non-standard embedded browsers (e.g. JavaFX WebView) as "not secure", so it likely
// wouldn't even complete a real login, on top of pulling in a ~150 MB Chromium runtime per OS.
// Manual paste uses the user's own real, already-trusted browser instead. allowedHosts/
// onUrlChanged are Android-only concerns (in-app navigation restriction/tracking) and are
// unused here — there's no in-app navigation to restrict or report.
@Composable
actual fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier,
    allowedHosts: Set<String>,
    onUrlChanged: (String) -> Unit,
) {
    var pastedCookie by remember(url) { mutableStateOf("") }

    Column(
        modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Desktop sign-in",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text =
                "1. Open the login page in your regular browser and sign in normally.\n" +
                    "2. Open DevTools (F12 or Cmd+Opt+I) → Network tab → reload the page.\n" +
                    "3. Click any request to this site, find the \"Cookie\" request header, and copy its full value.\n" +
                    "4. Paste it below.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = {
                runCatching {
                    Desktop.getDesktop().browse(URI(url))
                }.onFailure { Logger.e("PlatformWebView", "Failed to open system browser: ${it.message}") }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open login page in browser")
        }
        OutlinedTextField(
            value = pastedCookie,
            onValueChange = { pastedCookie = it },
            label = { Text("Pasted cookie") },
            placeholder = { Text("SAPISID=...; HSID=...; ...") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )
        Button(
            onClick = { onCookiesCaptured(pastedCookie.trim()) },
            enabled = pastedCookie.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Submit")
        }
    }
}
