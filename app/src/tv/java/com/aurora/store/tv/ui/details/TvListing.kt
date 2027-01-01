/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui.details

/** Never infer TV support from a landscape screenshot or a controller mention. */
internal fun declaresTv(label: String): Boolean = label.trim().lowercase() in setOf(
    "android tv", "google tv", "tv", "television", "تلفزيون", "التلفزيون", "تلفزيون android"
)
