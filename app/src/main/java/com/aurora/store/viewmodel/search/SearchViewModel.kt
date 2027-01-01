/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-FileCopyrightText: 2021 Rahul Kumar Patel <whyorean@gmail.com>
 * SPDX-FileCopyrightText: 2025 The Calyx Institute
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.aurora.store.viewmodel.search

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.api.SearchSuggestion
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.BundleCursor
import com.aurora.gplayapi.model.StreamBundle
import com.aurora.gplayapi.web.WebPlayClient
import com.aurora.store.AuroraApp
import com.aurora.store.data.PageResult
import com.aurora.store.data.event.AuthEvent
import com.aurora.store.data.model.SearchFilter
import com.aurora.store.data.paging.GenericPagingSource.Companion.manualPager
import com.aurora.store.data.providers.RecentSearchesProvider
import com.aurora.store.viewmodel.LatestRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

private const val TAG = "SearchViewModel"
private const val KEY_QUERY = "query"
private const val KEY_FILTER = "filter"

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val authProvider: com.aurora.store.data.providers.AuthProvider,
    private val webPlayClient: WebPlayClient,
    private val playClient: PlayClient,
    private val recentSearchesProvider: RecentSearchesProvider,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _suggestions = MutableStateFlow<List<SearchSuggestion>>(emptyList())
    val suggestions = _suggestions.asStateFlow()
    private val suggestionRequest = LatestRequest(viewModelScope)

    val recentSearches = recentSearchesProvider.queries

    val query: StateFlow<String?> = savedStateHandle.getStateFlow(KEY_QUERY, null)
    val filter: StateFlow<SearchFilter> = savedStateHandle.getStateFlow(KEY_FILTER, SearchFilter())

    // One pager, for the latest query: a new query replaces the previous pager instead of adding
    // another that stays cached (with every page it loaded) for the life of the view model.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val results = query.filterNotNull()
        .flatMapLatest { resultsFor(it) }
        .cachedIn(viewModelScope)

    val unfilteredApps: Flow<PagingData<App>> = results

    val apps = combine(filter, results) { filter, pagingData ->
        pagingData.filter { app ->
            when {
                filter.noAds && app.containsAds -> false
                filter.isFree && !app.isFree -> false
                app.rating.average < filter.minRating -> false
                app.installs < filter.minInstalls -> false
                else -> true
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PagingData.empty())

    fun filterResults(filter: SearchFilter) {
        savedStateHandle[KEY_FILTER] = filter
    }

    fun search(query: String, isUserSearch: Boolean = true) {
        if (query.isBlank()) return
        if (isUserSearch) recentSearchesProvider.add(query)
        savedStateHandle[KEY_QUERY] = query
    }

    fun removeRecentSearch(query: String) = recentSearchesProvider.remove(query)

    fun clearRecentSearches() = recentSearchesProvider.clear()

    // The TV screen keeps exactly one pager alive across a trip to Details. Changing
    // the text creates a fresh presenter, so old tiles cannot appear under a new title.
    private var tvScope: CoroutineScope? = null
    private var tvQuery: String? = null
    private var tvPager: Flow<PagingData<App>>? = null

    fun tvResults(text: String): Flow<PagingData<App>> {
        if (tvQuery == text) tvPager?.let { return it }
        clearTvResults()
        val scope = CoroutineScope(
            viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job])
        )
        tvScope = scope
        tvQuery = text
        return resultsFor(text, deviceFirst = true).cachedIn(scope).also { tvPager = it }
    }

    fun clearTvResults() {
        tvScope?.cancel()
        tvScope = null
        tvQuery = null
        tvPager = null
    }

    private fun resultsFor(query: String, deviceFirst: Boolean = false): Flow<PagingData<App>> {
        var cursor: BundleCursor? = null
        var lane = SearchLane.WEB

        fun StreamBundle.flatApps(): List<App> =
            clusters.flatMap { it.apps }.distinctBy { app -> app.packageName }

        return manualPager { page ->
            val items = try {
                val bundle = when (page) {
                    1 -> {
                        val first = if (deviceFirst) {
                            deviceSearchPage(
                                guest = !authProvider.isSignedIn,
                                device = { playClient.search.results(query) },
                                web = { webPlayClient.search.results(query) }
                            )
                        } else {
                            firstSearchPage(
                                web = { webPlayClient.search.results(query) },
                                account = { playClient.search.results(query) }
                            )
                        }
                        lane = first.lane
                        first.bundle
                    }

                    else -> cursor?.let {
                        when (lane) {
                            SearchLane.WEB -> webPlayClient.search.next(query, it)
                            SearchLane.ACCOUNT -> playClient.search.next(query, it)
                        }
                    }
                }
                cursor = bundle?.next
                val apps = bundle?.flatApps() ?: emptyList()
                val exactMatch = if (page == 1) appForPackageName(query.trim()) else null
                if (exactMatch != null) {
                    listOf(exactMatch) + apps.filterNot { it.packageName == exactMatch.packageName }
                } else {
                    apps
                }
            } catch (exception: PlayException.Unauthorized) {
                Log.w(TAG, "Search returned ${exception.code}, redirecting to Splash")
                AuroraApp.events.send(AuthEvent.SessionExpired())
                emptyList()
            }
            PageResult(items, hasMore = items.isNotEmpty() && cursor != null)
        }.flow
    }

    private suspend fun appForPackageName(query: String): App? {
        if (!PACKAGE_NAME.matches(query)) return null
        return try {
            playClient.apps.details(query)
        } catch (exception: PlayException.Unauthorized) {
            throw exception
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.i(TAG, "No app for package name $query", exception)
            null
        }
    }

    fun fetchSuggestions(query: String) {
        if (query.isBlank()) {
            suggestionRequest.cancel()
            _suggestions.value = emptyList()
            return
        }
        suggestionRequest.launch(
            fetch = { withContext(Dispatchers.IO) { webPlayClient.search.suggestions(query) } }
        ) { result ->
            result
                .onSuccess { _suggestions.value = it.filter { s -> s.title.isNotBlank() }.take(5) }
                .onFailure { Log.w(TAG, "Failed to fetch search suggestions", it) }
        }
    }

    companion object {
        private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    }
}
