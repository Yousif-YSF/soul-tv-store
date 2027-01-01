/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui
import com.aurora.store.compose.ui.splash.openGuestAfterFailure
import org.junit.Assert.assertEquals
import org.junit.Test

class GuestFallbackTest {
    @Test fun onlyRequestedUnboundOnlineTvSessionsFallBack() {
        for (mask in 0..31) {
            val bits = (0..4).map { (mask and (1 shl it)) != 0 }
            assertEquals("mask $mask", mask == 27,
                openGuestAfterFailure(bits[0], bits[1], bits[2], bits[3], bits[4]))
        }
    }
}
