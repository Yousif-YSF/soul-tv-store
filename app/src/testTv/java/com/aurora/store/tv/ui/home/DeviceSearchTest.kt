/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui.home

import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.StreamBundle
import com.aurora.gplayapi.model.StreamCluster
import com.aurora.store.viewmodel.search.SearchLane
import com.aurora.store.viewmodel.search.deviceSearchPage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DeviceSearchTest {
    private val found = StreamBundle(
        id = "results", clusters = listOf(StreamCluster(id = "first", apps = listOf(App(packageName = "fixture.tv"))))
    )

    @Test fun guestSkipsTheAccountSearchEntirely() = runBlocking {
        val page = deviceSearchPage(
            guest = true,
            device = { throw AssertionError("Guest queried a restricted endpoint") },
            web = { found }
        )
        assertEquals(SearchLane.WEB, page.lane)
        assertEquals(found, page.bundle)
    }

    @Test fun deviceResultsWinWithoutAWebQuery() = runBlocking {
        val page = deviceSearchPage(device = { found }, web = { error("Unexpected fallback") })
        assertEquals(SearchLane.ACCOUNT, page.lane)
        assertEquals(found, page.bundle)
    }

    @Test fun anonymousAndEmptySearchUseWebPaging() = runBlocking {
        val a = deviceSearchPage(device = { throw PlayException.RequiresAccount("Search") }, web = { found })
        val b = deviceSearchPage(device = { StreamBundle.EMPTY }, web = { found })
        assertEquals(SearchLane.WEB, a.lane)
        assertEquals(SearchLane.WEB, b.lane)
        assertEquals(a.bundle, b.bundle)
    }

    @Test fun cancellationAndSessionErrorsPropagate() {
        assertThrows(CancellationException::class.java) {
            runBlocking { deviceSearchPage(device = { throw CancellationException() }, web = { found }) }
        }
        assertThrows(PlayException.Unauthorized::class.java) {
            runBlocking { deviceSearchPage(device = { throw PlayException.Unauthorized(401) }, web = { found }) }
        }
    }
}
