/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Modified 2027-01-01 for Soul TV Store.
 */

package com.aurora.store.tv.ui.commons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.aurora.gplayapi.model.App
import com.aurora.store.R
import com.aurora.store.compose.composition.LocalAppMarkers
import com.aurora.store.data.model.AppMarker

private val TileShape = RoundedCornerShape(14.dp)
private val ArtworkShade = Brush.verticalGradient(
    0f to Color.Transparent, 0.38f to Color.Transparent, 1f to Color(0xF0060C14)
)

/** One bounded image per tile. Moving focus changes the outline without rescaling the artwork. */
@Composable
fun AppCard(app: App, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val banner = app.coverArtwork.url.isNotBlank()
    val url = if (banner) app.coverArtwork.url else app.iconArtwork.url
    val request = remember(context, url, banner) {
        if (url.isBlank()) null else ImageRequest.Builder(context)
            .data(url)
            .size(if (banner) 512 else 144, if (banner) 288 else 144)
            .crossfade(false)
            .build()
    }
    val marker = LocalAppMarkers.current.markerFor(app.packageName)
    Card(
        onClick = onClick,
        shape = CardDefaults.shape(TileShape),
        scale = CardDefaults.scale(focusedScale = 1f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                shape = TileShape
            )
        ),
        modifier = modifier.width(dimensionResource(R.dimen.tv_app_card_width))
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (banner) {
                AsyncImage(
                    model = request, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()
                )
                Box(Modifier.matchParentSize().background(ArtworkShade))
            } else {
                AsyncImage(
                    model = request, contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                        .size(62.dp).clip(RoundedCornerShape(13.dp))
                )
            }
            if (marker != null) {
                Text(
                    text = stringResource(
                        if (marker == AppMarker.UPDATE) R.string.action_update else R.string.status_installed
                    ),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .background(Color(0xDA0B1623), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            val label = if (banner) Color.White else MaterialTheme.colorScheme.onSurface
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = app.displayName.ifBlank { app.packageName },
                    color = label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = app.developerName.ifBlank { app.packageName },
                    color = label.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
