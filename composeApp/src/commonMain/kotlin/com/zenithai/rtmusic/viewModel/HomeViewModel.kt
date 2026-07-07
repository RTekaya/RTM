package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.home.Content
import com.maxrave.domain.data.model.home.HomeItem
import com.maxrave.domain.data.model.home.chart.Chart
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.utils.Resource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.launch

data class HomeUiState(
    val homeItems: List<HomeItem> = emptyList(),
    val continuation: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

private data class CountryChart(
    val countryCode: String,
    val label: String,
)

// Fixed "suggestions by country" sections, always shown in this order.
private val FIXED_COUNTRY_CHARTS =
    listOf(
        CountryChart("US", "Top charts – USA"),
        CountryChart("GB", "Top charts – UK"),
        CountryChart("FR", "Top charts – France"),
        CountryChart("TN", "Top charts – Tunisia"),
    )

class HomeViewModel(
    private val homeRepository: HomeRepository,
    private val dataStoreManager: DataStoreManager,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> get() = _uiState

    init {
        loadHomeData()
    }

    fun loadHomeData() {
        analytics.logEvent(AnalyticsEvent.HOME_LOAD)
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            homeRepository.getHomeData(viewString = "%1\$s views", songString = "Song").collect { resource ->
                when (resource) {
                    is Resource.Success -> {
                        val (continuation, items) = resource.data ?: (null to emptyList())
                        _uiState.value = HomeUiState(homeItems = items, continuation = continuation, isLoading = false)
                        loadCountryCharts()
                    }

                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = resource.message)
                        analytics.logEvent(AnalyticsEvent.ERROR_HOME_LOAD, mapOf("message" to resource.message))
                        log("loadHomeData: ${resource.message}")
                    }
                }
            }
        }
    }

    /**
     * Appends fixed "Top charts" sections for USA/UK/France/Tunisia, plus the user's own
     * content-location country (from [DataStoreManager.location]) if it isn't already one of
     * the four. Each section failure (e.g. an unsupported country code) is skipped silently —
     * the rest of the Home feed must not break because one chart call failed.
     */
    private fun loadCountryCharts() {
        viewModelScope.launch {
            val localCountry = dataStoreManager.location.first().uppercase()
            val charts =
                FIXED_COUNTRY_CHARTS +
                    if (FIXED_COUNTRY_CHARTS.none { it.countryCode == localCountry }) {
                        listOf(CountryChart(localCountry, "Top charts – $localCountry"))
                    } else {
                        emptyList()
                    }

            charts.forEach { chart ->
                val homeItem = homeRepository.getChartData(chart.countryCode).toHomeItem(chart.label)
                if (homeItem != null) {
                    _uiState.value = _uiState.value.copy(homeItems = _uiState.value.homeItems + homeItem)
                }
            }
        }
    }

    private suspend fun Flow<Resource<Chart>>.toHomeItem(label: String): HomeItem? {
        val chart =
            try {
                (lastOrNull() as? Resource.Success)?.data
            } catch (e: Exception) {
                log("loadCountryCharts: ${e.message}")
                null
            } ?: return null
        val contents =
            chart.listChartItem
                .flatMap { it.playlists }
                .map { playlist ->
                    Content(
                        album = null,
                        artists = null,
                        description = playlist.author,
                        isExplicit = null,
                        playlistId = playlist.id,
                        browseId = null,
                        thumbnails = playlist.thumbnails,
                        title = playlist.title,
                        videoId = null,
                        views = null,
                    )
                }
        if (contents.isEmpty()) return null
        return HomeItem(contents = contents, title = label)
    }

    fun loadMore() {
        val continuation = _uiState.value.continuation ?: return
        analytics.logEvent(AnalyticsEvent.HOME_LOAD_MORE)
        viewModelScope.launch {
            homeRepository.getHomeDataContinue(continuation, viewString = "%1\$s views", songString = "Song").collect { resource ->
                if (resource is Resource.Success) {
                    val (next, items) = resource.data ?: (null to emptyList())
                    _uiState.value = _uiState.value.copy(homeItems = _uiState.value.homeItems + items, continuation = next)
                }
            }
        }
    }
}
