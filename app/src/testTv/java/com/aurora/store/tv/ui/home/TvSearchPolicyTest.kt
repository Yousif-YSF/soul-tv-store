/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui.home

import com.aurora.store.tv.ui.details.declaresTv
import org.junit.Assert.*
import org.junit.Test

class TvSearchPolicyTest {
    @Test fun noRequestsForBlankOrSubmittedText() {
        assertNull(suggestionQuery("  ", null))
        assertNull(suggestionQuery("r", null))
        assertNull(suggestionQuery("Red Ball 4", "Red Ball 4"))
        assertEquals("red", suggestionQuery(" red  ", null))
    }

    @Test fun duplicatesNeverBecomeDuplicateKeys() {
        assertEquals(listOf("Red Ball 4", "Red Ball 3"), suggestionTitles(
            listOf("", " Red Ball 4 ", "red ball 4", "Red Ball 3", " Red "), "red"
        ))
        assertEquals(5, suggestionTitles((1..15).map { "app$it" }, "test").size)
    }

    @Test fun tvLabelsRequireActualEvidence() {
        assertTrue(declaresTv(" Android TV "))
        assertTrue(declaresTv("تلفزيون"))
        assertFalse(declaresTv("Wear OS"))
        assertFalse(declaresTv("HID Controller Support"))
        assertFalse(declaresTv("TV remote apps"))
    }
}
