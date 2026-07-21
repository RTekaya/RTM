package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.GoogleAccountEntity
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.AccountRepository
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class LogInUiState(
    val loggedIn: Boolean = false,
    val accountName: String? = null,
)

/**
 * YouTube cookie capture (LogInScreen) + Spotify `sp_dc` capture (SpotifyLoginScreen).
 * Scoped down from the full upstream LogInViewModel (which also manages multiple
 * simultaneous YouTube accounts - Milestone 11).
 */
class LogInViewModel(
    private val dataStoreManager: DataStoreManager,
    private val accountRepository: AccountRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(LogInUiState())
    val uiState: StateFlow<LogInUiState> get() = _uiState

    private var handledCookie = false

    fun onYouTubeCookieCaptured(cookie: String) {
        // YouTube only sets SAPISID once the login flow actually completes.
        if (handledCookie || !cookie.contains("SAPISID")) return
        handledCookie = true
        analytics.logEvent(AnalyticsEvent.LOGIN_YOUTUBE_COOKIE_CAPTURED)
        viewModelScope.launch {
            dataStoreManager.setCookie(cookie, pageId = null)
            dataStoreManager.setLoggedIn(true)
            val accounts = accountRepository.getAccountInfo(cookie).first()
            val account = accounts.firstOrNull()
            if (account != null) {
                accountRepository
                    .insertGoogleAccount(
                        GoogleAccountEntity(
                            email = account.email,
                            name = account.name,
                            thumbnailUrl = account.thumbnails.lastOrNull()?.url ?: "",
                            pageId = account.pageId,
                            isUsed = true,
                        ),
                    ).first()
            }
            _uiState.value = LogInUiState(loggedIn = true, accountName = account?.name)
        }
    }

    fun onSpotifyCookieCaptured(cookie: String) {
        val spdc = Regex("""sp_dc=([^;]+)""").find(cookie)?.groupValues?.get(1) ?: return
        analytics.logEvent(AnalyticsEvent.LOGIN_SPOTIFY_COOKIE_CAPTURED)
        viewModelScope.launch {
            dataStoreManager.setSpdc(spdc)
            _uiState.value = _uiState.value.copy(loggedIn = true)
        }
    }
}
