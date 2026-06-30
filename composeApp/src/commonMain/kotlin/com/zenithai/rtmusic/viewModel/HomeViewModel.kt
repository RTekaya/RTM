package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.home.HomeItem
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.utils.Resource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val homeItems: List<HomeItem> = emptyList(),
    val continuation: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class HomeViewModel(
    private val homeRepository: HomeRepository,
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
            homeRepository.getHomeData(viewString = "View", songString = "Song").collect { resource ->
                when (resource) {
                    is Resource.Success -> {
                        val (continuation, items) = resource.data ?: (null to emptyList())
                        _uiState.value = HomeUiState(homeItems = items, continuation = continuation, isLoading = false)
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

    fun loadMore() {
        val continuation = _uiState.value.continuation ?: return
        analytics.logEvent(AnalyticsEvent.HOME_LOAD_MORE)
        viewModelScope.launch {
            homeRepository.getHomeDataContinue(continuation, viewString = "View", songString = "Song").collect { resource ->
                if (resource is Resource.Success) {
                    val (next, items) = resource.data ?: (null to emptyList())
                    _uiState.value = _uiState.value.copy(homeItems = _uiState.value.homeItems + items, continuation = next)
                }
            }
        }
    }
}
