package com.maxrave.simpmusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

// Intent handling (deep links), runtime permissions, and service binding
// (12-media-android.md §3 / 20-android-app.md) land in Milestones 7's follow-up and 11.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            App()
        }
    }
}
