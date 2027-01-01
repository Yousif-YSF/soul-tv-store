/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Extracted and extended 2027-01-01 for Soul TV Store.
 */
package com.aurora.store.viewmodel.search

import android.util.Log
import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.model.StreamBundle
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "SearchRoutes"

internal enum class SearchLane { WEB, ACCOUNT }

internal data class FirstSearchPage(val bundle: StreamBundle, val lane: SearchLane)

/**
 * The web search answers first. When it finds nothing the account search is asked once:
 * a web reply that no longer parses also comes back empty. If the account search fails,
 * the web's empty page stands, as a fallback must not sign anyone out.
 */
internal suspend fun firstSearchPage(
    web: suspend () -> StreamBundle,
    account: suspend () -> StreamBundle
): FirstSearchPage {
    val fromWeb = web()
    if (fromWeb.clusters.any {
            it.apps.isNotEmpty()
        }
    ) {
        return FirstSearchPage(fromWeb, SearchLane.WEB)
    }

    val fromAccount = try {
        account()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Log.i(TAG, "Web search found nothing; the account search failed too", exception)
        return FirstSearchPage(fromWeb, SearchLane.WEB)
    }

    val found = fromAccount.clusters.sumOf { it.apps.size }
    return if (found > 0) {
        Log.w(TAG, "Web search found nothing; the account search found $found apps")
        FirstSearchPage(fromAccount, SearchLane.ACCOUNT)
    } else {
        Log.i(TAG, "No results from either search")
        FirstSearchPage(fromWeb, SearchLane.WEB)
    }
}

/** Web search ignores PlayFormFactor.TV. Prefer Play's device-aware search when available.
 * Anonymous sessions may lack SEARCH, so the regular web catalog remains available. */
internal suspend fun deviceSearchPage(
    device: suspend () -> StreamBundle,
    web: suspend () -> StreamBundle,
    guest: Boolean = false
): FirstSearchPage {
    // The account-free client supports app details and downloads, not search.
    // Avoid a device session round-trip and an unnecessary authentication failure.
    if (guest) return FirstSearchPage(web(), SearchLane.WEB)
    val page = try {
        device()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PlayException.Unauthorized) {
        throw e
    } catch (_: Exception) {
        null
    }
    if (page != null && page.clusters.any { it.apps.isNotEmpty() }) {
        return FirstSearchPage(page, SearchLane.ACCOUNT)
    }
    return FirstSearchPage(web(), SearchLane.WEB)
}
