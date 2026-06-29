package com.maxrave.simpmusic.ui.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentHeight
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.MainActivity
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Now-playing home-screen widget (20-android-app.md §5). Driven entirely by the same Koin
 * [SharedViewModel] singleton the app uses, not a direct player reference — Glance widgets run
 * in their own composition outside the activity, so state must come through this shared,
 * process-wide source (the doc's "not a direct player ref" gotcha).
 *
 * Scoped down from upstream's version: no palette-driven background color extraction
 * (`kmpalette` isn't a dependency of this reconstruction) and no custom drawable icon set —
 * uses a flat theme background and Glance's stock [CircleIconButton] with Material icons.
 */
class MainAppWidget :
    GlanceAppWidget(),
    KoinComponent {
    private val sharedViewModel: SharedViewModel by inject()

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        provideContent {
            val controllerState by sharedViewModel.controllerState.collectAsState()
            val nowPlaying by sharedViewModel.nowPlayingState.collectAsState()

            val title = nowPlaying.mediaItem.metadata.title ?: "Not playing"
            val artist = nowPlaying.mediaItem.metadata.artist.orEmpty()

            GlanceTheme {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        GlanceModifier
                            .fillMaxSize()
                            .background(GlanceTheme.colors.background)
                            .clickable(actionStartActivity<MainActivity>())
                            .padding(12.dp),
                ) {
                    Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        Text(
                            text = title,
                            maxLines = 1,
                            style =
                                TextStyle(
                                    color = GlanceTheme.colors.onBackground,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Start,
                                ),
                            modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
                        )
                        Text(
                            text = artist,
                            maxLines = 1,
                            style =
                                TextStyle(
                                    color = ColorProvider(Color.Gray),
                                    textAlign = TextAlign.Start,
                                ),
                            modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    CircleIconButton(
                        imageProvider = androidx.glance.ImageProvider(android.R.drawable.ic_media_previous),
                        contentDescription = "Previous",
                        enabled = controllerState.isPreviousAvailable,
                        onClick = { sendEvent(PlayerEvent.Previous) },
                        modifier = GlanceModifier.size(36.dp),
                    )
                    Spacer(GlanceModifier.width(4.dp))
                    CircleIconButton(
                        imageProvider =
                            androidx.glance.ImageProvider(
                                if (controllerState.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                            ),
                        contentDescription = if (controllerState.isPlaying) "Pause" else "Play",
                        onClick = { sendEvent(PlayerEvent.PlayPause) },
                        modifier = GlanceModifier.size(40.dp),
                    )
                    Spacer(GlanceModifier.width(4.dp))
                    CircleIconButton(
                        imageProvider = androidx.glance.ImageProvider(android.R.drawable.ic_media_next),
                        contentDescription = "Next",
                        enabled = controllerState.isNextAvailable,
                        onClick = { sendEvent(PlayerEvent.Next) },
                        modifier = GlanceModifier.size(36.dp),
                    )
                }
            }
        }
    }

    private fun sendEvent(event: PlayerEvent) {
        sharedViewModel.onUIEvent(event)
    }

    companion object {
        suspend fun updateAll(context: Context) {
            val widget = MainAppWidget()
            val manager = GlanceAppWidgetManager(context)
            manager.getGlanceIds(MainAppWidget::class.java).forEach { id ->
                widget.update(context, id)
            }
        }
    }
}

/** Observes playback state for the process lifetime and pushes Glance widget refreshes. */
fun observeWidgetUpdates(
    context: Context,
    sharedViewModel: SharedViewModel,
    scope: CoroutineScope,
) {
    scope.launch {
        sharedViewModel.controllerState.collect {
            runCatching { MainAppWidget.updateAll(context) }
                .onFailure { Logger.w("MainAppWidget", "updateAll failed: ${it.message}") }
        }
    }
    scope.launch {
        sharedViewModel.nowPlayingState.collect {
            runCatching { MainAppWidget.updateAll(context) }
                .onFailure { Logger.w("MainAppWidget", "updateAll failed: ${it.message}") }
        }
    }
}
