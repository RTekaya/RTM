package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.DataStoreManager.Values.TRUE
import com.maxrave.domain.repository.AccountRepository
import com.maxrave.domain.repository.CacheRepository
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.expect.clearWebViewCookies
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val normalizeVolume: Boolean = false,
    val skipSilent: Boolean = false,
    val sponsorBlockEnabled: Boolean = false,
    val explicitContentEnabled: Boolean = true,
    val saveRecentSongAndQueue: Boolean = true,
    val localTrackingEnabled: Boolean = false,
    val watchVideoInsteadOfPlayingAudio: Boolean = false,
    val blurPlayerBackground: Boolean = false,
    val crossfadeDuration: Int = 0,
    val maxSongCacheSizeMb: Int = -1,
    val aiProvider: String = "",
    val aiApiKey: String = "",
    val spdc: String = "",
    val loggedIn: Boolean = false,
    val accountName: String? = null,
)

/**
 * Real (working, persisted) settings — a representative subset of every category in
 * 02-settings-and-preferences.md (playback/audio, SponsorBlock, privacy, AI, Spotify,
 * storage). Not every one of that doc's ~100 controls is wired yet; the rest (account/multi-
 * login UI, backup scheduling, per-app language, update channel, ...) land incrementally.
 */
class SettingsViewModel(
    private val dataStoreManager: DataStoreManager,
    private val cacheRepository: CacheRepository,
    private val accountRepository: AccountRepository,
) : BaseViewModel() {
    private data class PlaybackGroup(
        val normalizeVolume: Boolean,
        val skipSilent: Boolean,
        val sponsorBlockEnabled: Boolean,
        val explicitContentEnabled: Boolean,
        val saveRecentSongAndQueue: Boolean,
    )

    private data class PlaybackGroup2(
        val localTrackingEnabled: Boolean,
        val watchVideoInsteadOfPlayingAudio: Boolean,
        val blurPlayerBackground: Boolean,
        val crossfadeDuration: Int,
        val maxSongCacheSizeMb: Int,
    )

    private data class ServicesGroup(
        val aiProvider: String,
        val aiApiKey: String,
        val spdc: String,
    )

    private data class AccountGroup(
        val loggedIn: Boolean,
        val accountName: String?,
    )

    val uiState: StateFlow<SettingsUiState> =
        combine(
            combine(
                dataStoreManager.normalizeVolume.map { it == TRUE },
                dataStoreManager.skipSilent.map { it == TRUE },
                dataStoreManager.sponsorBlockEnabled.map { it == TRUE },
                dataStoreManager.explicitContentEnabled.map { it == TRUE },
                dataStoreManager.saveRecentSongAndQueue.map { it == TRUE },
            ) { normalize, skipSilent, sponsorBlock, explicit, saveQueue ->
                PlaybackGroup(normalize, skipSilent, sponsorBlock, explicit, saveQueue)
            },
            combine(
                dataStoreManager.localTrackingEnabled.map { it == TRUE },
                dataStoreManager.watchVideoInsteadOfPlayingAudio.map { it == TRUE },
                dataStoreManager.blurPlayerBackground.map { it == TRUE },
                dataStoreManager.crossfadeDuration,
                dataStoreManager.maxSongCacheSize,
            ) { localTracking, watchVideo, blur, crossfade, cacheSize ->
                PlaybackGroup2(localTracking, watchVideo, blur, crossfade, cacheSize)
            },
            combine(
                dataStoreManager.aiProvider,
                dataStoreManager.aiApiKey,
                dataStoreManager.spdc,
            ) { provider, apiKey, spdc ->
                ServicesGroup(provider, apiKey, spdc)
            },
            combine(
                dataStoreManager.loggedIn.map { it == TRUE },
                accountRepository.getUsedGoogleAccount().map { it?.name },
            ) { loggedIn, accountName ->
                AccountGroup(loggedIn, accountName)
            },
        ) { group1, group2, group3, group4 ->
            SettingsUiState(
                normalizeVolume = group1.normalizeVolume,
                skipSilent = group1.skipSilent,
                sponsorBlockEnabled = group1.sponsorBlockEnabled,
                explicitContentEnabled = group1.explicitContentEnabled,
                saveRecentSongAndQueue = group1.saveRecentSongAndQueue,
                localTrackingEnabled = group2.localTrackingEnabled,
                watchVideoInsteadOfPlayingAudio = group2.watchVideoInsteadOfPlayingAudio,
                blurPlayerBackground = group2.blurPlayerBackground,
                crossfadeDuration = group2.crossfadeDuration,
                maxSongCacheSizeMb = group2.maxSongCacheSizeMb,
                aiProvider = group3.aiProvider,
                aiApiKey = group3.aiApiKey,
                spdc = group3.spdc,
                loggedIn = group4.loggedIn,
                accountName = group4.accountName,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setNormalizeVolume(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_NORMALIZE_VOLUME_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setNormalizeVolume(enabled)
        }

    fun setSkipSilent(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_SKIP_SILENT_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setSkipSilent(enabled)
        }

    fun setSponsorBlockEnabled(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_SPONSORBLOCK_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setSponsorBlockEnabled(enabled)
        }

    fun setExplicitContentEnabled(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_EXPLICIT_CONTENT_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setExplicitContentEnabled(enabled)
        }

    fun setSaveRecentSongAndQueue(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_SAVE_RECENT_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setSaveRecentSongAndQueue(enabled)
        }

    fun setLocalTrackingEnabled(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_LOCAL_TRACKING_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setLocalTrackingEnabled(enabled)
        }

    fun setWatchVideoInsteadOfPlayingAudio(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_WATCH_VIDEO_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setWatchVideoInsteadOfPlayingAudio(enabled)
        }

    fun setBlurPlayerBackground(enabled: Boolean) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_BLUR_BACKGROUND_CHANGED, mapOf("enabled" to enabled))
            dataStoreManager.setBlurPlayerBackground(enabled)
        }

    fun setCrossfadeDuration(durationMs: Int) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_CROSSFADE_DURATION_CHANGED, mapOf("duration_ms" to durationMs))
            dataStoreManager.setCrossfadeDuration(durationMs)
        }

    fun setMaxSongCacheSize(sizeMb: Int) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_MAX_CACHE_SIZE_CHANGED, mapOf("size_mb" to sizeMb))
            dataStoreManager.setMaxSongCacheSize(sizeMb)
        }

    fun setAiProvider(provider: String) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_AI_PROVIDER_CHANGED, mapOf("provider" to provider))
            dataStoreManager.setAIProvider(provider)
        }

    // Never log the API key value itself — only that one was set.
    fun setAiApiKey(apiKey: String) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_AI_API_KEY_SET)
            dataStoreManager.setAIApiKey(apiKey)
        }

    fun logOut() =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_LOG_OUT_YOUTUBE)
            accountRepository.getUsedGoogleAccount().first()?.let { account ->
                accountRepository.deleteGoogleAccount(account.email)
            }
            dataStoreManager.setCookie("", pageId = null)
            dataStoreManager.setLoggedIn(false)
            clearWebViewCookies()
        }

    fun clearSpotifyLogin() =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_CLEAR_SPOTIFY_LOGIN)
            dataStoreManager.setSpdc("")
        }

    fun clearCache(cacheName: String) =
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.SETTING_CLEAR_CACHE, mapOf("cache_name" to cacheName))
            cacheRepository.clearCache(cacheName)
        }
}
