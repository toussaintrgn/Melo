package org.francestudent.melo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.RecentSearches
import org.francestudent.melo.data.SearchCategory
import org.francestudent.melo.graph
import org.francestudent.melo.model.SearchItem
import java.io.IOException

data class SearchState(
    val query: String = "",
    /** The search the results belong to; empty before the first one. */
    val submitted: String = "",
    val suggestions: List<String> = emptyList(),
    val recents: List<String> = emptyList(),
    val category: SearchCategory = SearchCategory.All,
    val items: List<SearchItem> = emptyList(),
    val continuation: String? = null,
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
    /** The next page could not be loaded: it is asked again by hand. */
    val loadMoreFailed: Boolean = false,
    /** True once results (even empty ones) match the current query. */
    val isComplete: Boolean = false,
) {
    /** Suggestions are shown while typing, results once a search is submitted. */
    val showsSuggestions get() = query.isNotEmpty() && query != submitted
}

private const val SUGGESTION_DELAY_MS = 250L
private const val SUGGESTION_LIMIT = 8

class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val client = application.graph.innerTube
    private val recents = RecentSearches(application)
    private val _state = MutableStateFlow(SearchState(recents = recents.all()))
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var job: Job? = null
    private var suggestionJob: Job? = null

    /** Typing only asks for suggestions, as on iOS. */
    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        suggestionJob?.cancel()
        val text = query.trim()
        if (text.isEmpty()) {
            job?.cancel()
            _state.update { SearchState(category = it.category, query = it.query, recents = it.recents) }
            return
        }
        if (text == _state.value.submitted) return
        suggestionJob = viewModelScope.launch {
            delay(SUGGESTION_DELAY_MS)
            val suggestions = try {
                client.suggestions(text).take(SUGGESTION_LIMIT)
            } catch (_: IOException) {
                emptyList()
            } catch (_: DecodingException) {
                emptyList()
            }
            _state.update { it.copy(suggestions = suggestions) }
        }
    }

    fun submit() = search(_state.value.query)

    fun search(text: String) {
        val query = text.trim()
        if (query.isEmpty()) return
        suggestionJob?.cancel()
        job?.cancel()
        val searches = recents.add(query)
        _state.update {
            it.copy(
                query = query, submitted = query, suggestions = emptyList(), recents = searches,
                items = emptyList(), continuation = null, isLoading = true, hasFailed = false, loadMoreFailed = false,
                isComplete = false,
            )
        }
        val category = _state.value.category
        job = viewModelScope.launch {
            try {
                val page = client.search(query, category)
                _state.update {
                    it.copy(items = page.items, continuation = page.continuation, isLoading = false, isComplete = true)
                }
            } catch (_: IOException) {
                _state.update { it.copy(isLoading = false, hasFailed = true) }
            }
        }
    }

    fun setCategory(category: SearchCategory) {
        if (category == _state.value.category) return
        _state.update { it.copy(category = category) }
        search(_state.value.submitted)
    }

    fun removeRecent(text: String) {
        val searches = recents.remove(text)
        _state.update { it.copy(recents = searches) }
    }

    fun clearRecents() {
        val searches = recents.clear()
        _state.update { it.copy(recents = searches) }
    }

    fun loadMore() {
        val current = _state.value
        val token = current.continuation ?: return
        if (current.isLoading) return
        _state.update { it.copy(isLoading = true, loadMoreFailed = false) }
        job = viewModelScope.launch {
            try {
                val page = client.more(token, current.category)
                _state.update {
                    it.copy(
                        items = (it.items + page.items).distinctBy(SearchItem::key),
                        continuation = page.continuation, isLoading = false,
                    )
                }
            } catch (_: IOException) {
                // The results already shown stay usable.
                _state.update { it.copy(isLoading = false, loadMoreFailed = true) }
            }
        }
    }
}
