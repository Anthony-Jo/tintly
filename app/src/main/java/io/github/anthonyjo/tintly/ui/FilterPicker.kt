package io.github.anthonyjo.tintly.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anthonyjo.tintly.filter.FilterCarousel
import io.github.anthonyjo.tintly.filter.FilterSpec
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.abs

private val ItemWidth = 76.dp
private val ThumbnailSize = 56.dp

/**
 * Endless, snapping filter row (stage 1 behaviour): the item that settles in the centre is the
 * selected filter. Tapping an item scrolls it to the centre. Each item shows the live [thumbnails]
 * picture of its filter, or the filter's placeholder colour until the first one arrives.
 * [onVisibilityChanged] reports whether the row is on screen, so the renderer can stop drawing
 * thumbnails nobody sees.
 */
@Composable
fun FilterPicker(
    filters: List<FilterSpec>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    thumbnails: Map<String, ImageBitmap> = emptyMap(),
    onVisibilityChanged: (Boolean) -> Unit = {},
) {
    val carousel = remember(filters.size) { FilterCarousel(filters.size) }
    val selectedIndex = filters.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = carousel.initialPosition(selectedIndex))
    val scope = rememberCoroutineScope()
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnVisibility by rememberUpdatedState(onVisibilityChanged)
    val reportedVisible = remember { BooleanArray(1) } // last reported value; not state, no recomposition
    fun report(visible: Boolean) {
        if (reportedVisible[0] != visible) {
            reportedVisible[0] = visible
            currentOnVisibility(visible)
        }
    }
    DisposableEffect(Unit) {
        onDispose { report(false) }
    }

    // Commit the centred item once scrolling (fling + snap, or a tap's animation) stops.
    LaunchedEffect(listState, carousel) {
        snapshotFlow { listState.isScrollInProgress }
            .filter { inProgress -> !inProgress }
            .collect {
                listState.centeredPosition()?.let { currentOnSelect(filters[carousel.indexAt(it)].id) }
            }
    }

    // Selection changed from outside (restore): scroll the shortest way to it.
    LaunchedEffect(selectedIndex) {
        val current = listState.centeredPosition() ?: return@LaunchedEffect
        if (carousel.indexAt(current) != selectedIndex && !listState.isScrollInProgress) {
            listState.animateScrollToItem(carousel.closestPosition(current, selectedIndex))
        }
    }

    BoxWithConstraints(
        modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            report(coordinates.isAttached && bounds.width > 0f && bounds.height > 0f)
        },
    ) {
        val sidePadding = ((maxWidth - ItemWidth) / 2).coerceAtLeast(0.dp)
        LazyRow(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Center),
            contentPadding = PaddingValues(horizontal = sidePadding),
            modifier = Modifier.testTag("filterPicker"),
        ) {
            items(count = carousel.itemCount) { position ->
                val spec = filters[carousel.indexAt(position)]
                FilterItem(
                    spec = spec,
                    thumbnail = thumbnails[spec.id],
                    selected = spec.id == selectedId,
                    onClick = { scope.launch { listState.animateScrollToItem(position) } },
                )
            }
        }
        // Centre ring, like stage 1's selection indicator.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = 4.dp)
                .size(ThumbnailSize + 8.dp)
                .border(2.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun FilterItem(spec: FilterSpec, thumbnail: ImageBitmap?, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
        modifier = Modifier
            .width(ItemWidth)
            .clickable(onClick = onClick),
    ) {
        Spacer(Modifier.height(8.dp))
        val circle = Modifier
            .size(ThumbnailSize)
            .clip(CircleShape)
            .background(placeholderColor(spec))
        if (thumbnail == null) {
            Box(circle.testTag("placeholder:${spec.id}"))
        } else {
            // The renderer already centre-crops to a square, so the bitmap only needs scaling.
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = circle.testTag("thumbnail:${spec.id}"),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(FilterNames.titleRes(spec)),
            color = if (selected) Color.White else Color(0xFFB0B0B0),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

internal fun placeholderColor(spec: FilterSpec): Color = Color(0xFF000000.toInt() or spec.placeholderRgb)

/** The list position whose centre is closest to the viewport centre. */
private fun LazyListState.centeredPosition(): Int? {
    val info = layoutInfo
    if (info.visibleItemsInfo.isEmpty()) return null
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
}
