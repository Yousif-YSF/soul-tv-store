/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui.home

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.paging.PagingData
import com.aurora.gplayapi.model.App
import com.aurora.store.IsolatedTest
import com.aurora.store.tv.theme.Theme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class TvRemoteSearchTest : IsolatedTest() {
    @Test
    fun downReachesResultsAndNeverReopensEditor() {
        val ready = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val cards = (0..11).map { App(packageName = "fixture.app$it", displayName = "App $it") }
        setContent {
            Theme {
                TvSearchContent(
                    onAppClick = {}, recent = emptyList(), suggestions = emptyList(),
                    suggest = {}, record = { calls.add(it) }, discard = {}, clearHistory = {},
                    pages = { flow { ready.await(); emit(PagingData.from(cards)) } }
                )
            }
        }
        with(composeTestRule) {
            onNodeWithTag("tv-query").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
            waitForIdle()
            onNodeWithTag("tv-editor").performTextInput("Red Ball 4")
            onNodeWithTag("tv-editor").performImeAction()
            waitForIdle()
            onNodeWithTag("tv-query").performKeyInput { pressKey(Key.DirectionDown) }
            ready.complete(Unit)
            waitUntil(15_000) {
                onAllNodes(hasTestTag("tv-result-0") and isFocused()).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("tv-result-0").performKeyInput { pressKey(Key.DirectionUp) }
            onNodeWithTag("tv-query").assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
            onNodeWithTag("tv-result-0").assertIsFocused()
                .performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithTag("tv-result-1").assertIsFocused()
            onNodeWithTag("tv-editor").assertDoesNotExist()
            assertEquals(listOf("Red Ball 4"), calls)
        }
    }
}
