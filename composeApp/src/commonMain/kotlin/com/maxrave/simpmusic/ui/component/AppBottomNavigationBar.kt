package com.maxrave.simpmusic.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

enum class BottomNavTab(val label: String) {
    Home("Home"),
    Search("Search"),
    Library("Library"),
}

// LiquidGlassAppBottomNavigationBar (the "liquid glass" Android variant) is deferred to
// Milestone 9 along with the rest of the visual-polish libraries (15-ui-components-and-theme.md).
@Composable
fun AppBottomNavigationBar(
    selected: BottomNavTab,
    onSelect: (BottomNavTab) -> Unit,
) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == BottomNavTab.Home,
            onClick = { onSelect(BottomNavTab.Home) },
            icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
            label = { Text("Home") },
        )
        NavigationBarItem(
            selected = selected == BottomNavTab.Search,
            onClick = { onSelect(BottomNavTab.Search) },
            icon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
            label = { Text("Search") },
        )
        NavigationBarItem(
            selected = selected == BottomNavTab.Library,
            onClick = { onSelect(BottomNavTab.Library) },
            icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = "Library") },
            label = { Text("Library") },
        )
    }
}
