package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.searchResult.songs.SongsResult
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.utils.Resource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val songs: List<SongsResult> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

class SearchViewModel(
    private val searchRepository: SearchRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> get() = _uiState

    fun onQueryChange(query: String) {
        analytics.logEvent(AnalyticsEvent.SEARCH_QUERY_CHANGE)
        _uiState.value = _uiState.value.copy(query = query)
    }

    fun search(query: String = _uiState.value.query) {
        if (query.isBlank()) return
        analytics.logEvent(AnalyticsEvent.SEARCH_SUBMIT, mapOf("query_length" to query.length))
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, query = query, error = null)
            searchRepository.getSearchDataSong(query).collect { resource ->
                when (resource) {
                    is Resource.Success ->
                        _uiState.value = _uiState.value.copy(songs = resource.data ?: arrayListOf(), isLoading = false)

                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = resource.message)
                        analytics.logEvent(AnalyticsEvent.ERROR_SEARCH, mapOf("message" to resource.message))
                        log("search: ${resource.message}")
                    }
                }
            }
        }
    }
}
