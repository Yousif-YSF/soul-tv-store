/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Modified 2027-01-01 for Soul TV Store.
 */

package com.aurora.store.tv.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.tv.material3.*
import com.aurora.gplayapi.model.App
import com.aurora.store.R
import com.aurora.store.compose.composable.appKey
import com.aurora.store.tv.ui.browse.CenteredProgress
import com.aurora.store.tv.ui.commons.AppCard
import com.aurora.store.tv.ui.commons.rememberFocusMemory
import com.aurora.store.tv.ui.commons.remembersFocus
import com.aurora.store.viewmodel.search.SearchViewModel
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
fun SearchSection(
    onAppClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    TvSearchContent(
        onAppClick = onAppClick,
        recent = recent,
        suggestions = suggestions.map { it.title },
        suggest = viewModel::fetchSuggestions,
        record = { viewModel.search(it) },
        pages = viewModel::tvResults,
        discard = viewModel::clearTvResults,
        clearHistory = viewModel::clearRecentSearches,
        modifier = modifier
    )
}

@Composable
internal fun TvSearchContent(
    onAppClick: (String) -> Unit,
    recent: List<String>,
    suggestions: List<String>,
    suggest: (String) -> Unit,
    record: (String) -> Unit,
    pages: (String) -> Flow<PagingData<App>>,
    discard: () -> Unit,
    clearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var committed by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var moveToResults by remember { mutableStateOf(false) }
    var inSearch by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val editor = remember { FocusRequester() }
    var barFocused by remember { mutableStateOf(false) }
    var returnToField by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val suggestionText = suggestionQuery(draft, committed)

    LaunchedEffect(suggestionText) {
        suggest("")
        if (suggestionText != null) {
            delay(SUGGESTION_DELAY_MS)
            suggest(suggestionText)
        }
    }
    DisposableEffect(Unit) {
        onDispose { suggest("") }
    }

    fun focusField() {
        editing = false
        keyboard?.hide()
        returnToField = true
    }

    // Wait for the button to replace BasicTextField in the composition. Requesting
    // focus one frame after a key event alone can race this change on slower TVs.
    LaunchedEffect(returnToField, editing) {
        if (returnToField && !editing) {
            field.requestFocus()
            returnToField = false
        }
    }

    fun clear() {
        moveToResults = false
        draft = ""
        committed = null
        discard()
        focusField()
    }

    fun search(value: String) {
        val text = value.trim()
        if (text.isEmpty()) {
            clear()
            return
        }
        suggest("")
        record(text)
        draft = text
        committed = text
        moveToResults = true
        focusField()
    }

    // Back leaves the editor first, then the result grid, then the query.
    BackHandler(enabled = inSearch && (editing || draft.isNotEmpty())) {
        moveToResults = false
        if (editing || !fieldFocused) focusField() else clear()
    }

    Column(
        modifier = modifier.fillMaxSize()
            .onFocusChanged { inSearch = it.hasFocus }
            .focusGroup()
            .onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key in Directions && it.key != Key.DirectionDown) moveToResults = false
                false
            }
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp)
                .onFocusChanged { barFocused = it.hasFocus }
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    // Down exits text editing, including on keyboards that dismiss
                    // without ever sending ImeAction.Search. Never send Down to the IME.
                    if (event.key != Key.DirectionDown || draft.isBlank()) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        if (committed == null) search(draft)
                        else {
                            if (editing) focusField()
                            moveToResults = true
                        }
                    }
                    true
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val hint = stringResource(R.string.search_hint)
            val inputModifier = Modifier.weight(1f).height(48.dp)
            if (editing) {
                var value by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
                var hadFocus by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    awaitFrame()
                    editor.requestFocus()
                    keyboard?.show()
                }
                BasicTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        if (it.text != draft) {
                            draft = it.text
                            committed = null
                            moveToResults = false
                            discard()
                        }
                    },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { search(draft) },
                        onDone = { search(draft) },
                        onGo = { search(draft) }
                    ),
                    modifier = inputModifier.testTag("tv-editor").focusRequester(editor)
                        .onFocusChanged {
                            if (it.isFocused) hadFocus = true
                            else if (hadFocus) editing = false
                        }
                        .onPreviewKeyEvent {
                            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (it.key) {
                                Key.Enter, Key.NumPadEnter -> {
                                    search(draft)
                                    true
                                }
                                else -> false
                            }
                        }
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
                        .padding(horizontal = 18.dp),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            if (draft.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    }
                )
            } else {
                Button(
                    onClick = { returnToField = false; editing = true; moveToResults = false },
                    scale = ButtonDefaults.scale(focusedScale = 1f),
                    modifier = inputModifier.testTag("tv-query").focusRequester(field)
                        .onFocusChanged { fieldFocused = it.isFocused }
                ) {
                    Icon(painterResource(R.drawable.ic_round_search), contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = draft.ifEmpty { hint },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (draft.isNotBlank()) {
                Button(onClick = { search(draft) }) { Text(stringResource(R.string.action_search)) }
            }
            if (draft.isNotEmpty()) {
                Button(onClick = ::clear) { Text(stringResource(R.string.action_clear)) }
            }
        }

        val query = committed
        if (query == null) {
            val choices = suggestionTitles(suggestions, draft)
            if (choices.isNotEmpty() && suggestionText != null) {
                SearchRow(stringResource(R.string.soul_suggestions), choices, ::search)
            }
            if (recent.isNotEmpty()) {
                SearchRow(stringResource(R.string.search_recent_title), recent, ::search) {
                    focusField()
                    clearHistory()
                }
            }
            SearchRow(
                stringResource(R.string.soul_try),
                listOf("Red Ball 4", stringResource(R.string.soul_media), stringResource(R.string.soul_music),
                    stringResource(R.string.soul_files), stringResource(R.string.soul_weather)),
                { term ->
                    if (term == "Red Ball 4") onAppClick("com.FDGEntertainment.redball4.gp")
                    else search(term)
                }
            )
        } else {
            key(query) {
                val results = remember(query) { pages(query) }.collectAsLazyPagingItems()
                Text(
                    stringResource(R.string.soul_results, query),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                SearchResults(
                    results, onAppClick, query,
                    takeFocus = moveToResults && inSearch && barFocused && !editing,
                    onFocused = { moveToResults = false }
                )
            }
        }
    }
}

private val Directions = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

@Composable
private fun SearchRow(
    heading: String,
    choices: List<String>,
    run: (String) -> Unit,
    clear: (() -> Unit)? = null
) {
    Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    ) {
        if (clear != null) {
            item { Button(onClick = clear) { Text(stringResource(R.string.soul_clear_history)) } }
        }
        items(choices, key = { it }) { choice ->
            Button(onClick = { run(choice) }) {
                Text(choice, modifier = Modifier.widthIn(max = 220.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun SearchResults(
    results: LazyPagingItems<App>,
    onAppClick: (String) -> Unit,
    query: String = "",
    takeFocus: Boolean = false,
    onFocused: () -> Unit = {}
) {
    val focus = rememberFocusMemory()
    val first = remember { FocusRequester() }
    val refresh = results.loadState.refresh
    val hasItems = results.itemCount > 0
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    LaunchedEffect(takeFocus, hasItems, refresh) {
        if (takeFocus && (hasItems || refresh is LoadState.Error)) {
            if (hasItems) {
                grid.scrollToItem(0)
                snapshotFlow { grid.layoutInfo.visibleItemsInfo.any { it.index == 0 } }.first { it }
            }
            awaitFrame()
            if (first.requestFocus()) onFocused()
        }
    }
    if (!hasItems) {
        when (refresh) {
            is LoadState.Loading -> CenteredProgress()
            else -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
            ) {
                if (refresh is LoadState.Error) {
                    Text(stringResource(R.string.soul_search_failed))
                    Button(onClick = { results.retry() }, modifier = Modifier.focusRequester(first)) {
                        Text(stringResource(R.string.action_retry))
                    }
                } else {
                    Text(stringResource(R.string.soul_empty, query), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.search_no_results_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Adaptive(dimensionResource(R.dimen.tv_app_card_width)),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(count = results.itemCount, key = { results.appKey(it) }) { index ->
            results[index]?.let { app ->
                AppCard(
                    app = app,
                    onClick = { onAppClick(app.packageName) },
                    modifier = Modifier.fillMaxWidth().testTag("tv-result-$index")
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                        .remembersFocus(focus, results.appKey(index).toString())
                )
            }
        }
        if (results.loadState.append is LoadState.Error) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.soul_more_failed))
                    Button(onClick = { results.retry() }) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
    }
}
