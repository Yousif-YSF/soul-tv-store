/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.aurora.store.tv.ui.home

/** Only the unfinished text needs suggestions. A pasted Android package also searches as-is. */
internal fun suggestionQuery(draft: String, committed: String?): String? =
    draft.trim().takeIf { committed == null && it.length >= 2 }

internal fun suggestionTitles(titles: List<String>, draft: String): List<String> =
    titles.asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(draft.trim(), ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .take(5)
        .toList()

internal const val SUGGESTION_DELAY_MS = 300L
