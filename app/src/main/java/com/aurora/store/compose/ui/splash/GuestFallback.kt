/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.compose.ui.splash

internal fun openGuestAfterFailure(
    tv: Boolean, requestedAnonymous: Boolean, signedIn: Boolean,
    online: Boolean, dispenserProblem: Boolean
): Boolean = tv && requestedAnonymous && !signedIn && online && dispenserProblem
