package com.xblackbytesx.slopstream.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.ui.theme.Dims
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv

/** What a tile can do; screens implement it, tests and previews fake it. */
interface VideoActions {
    fun play(row: VideoRow)
    fun menu(row: VideoRow)
    fun prefetch(row: VideoRow)
}

/** Frames [VideoGrid] keeps trying to put focus back on a tile. */
private const val RESTORE_FRAMES = 20

/** The grid key of a row, also what [VideoGrid]'s `restoreFocusKey` names. */
fun VideoRow.tileKey(): String = "$source:$remoteId"

/**
 * A grid of tiles over a paged query. Keys are stable (source:id), so a refresh that inserts new
 * uploads at the top keeps the focused tile where it was.
 *
 * [restoreFocusKey]: the tile to scroll to and focus when the grid (re)enters composition, the
 * one last played or opened. On a TV this brings the remote back where it was after the player
 * closes; without it focus falls to the first focusable thing, the navigation rail.
 */
@Composable
fun VideoGrid(
    items: LazyPagingItems<VideoRow>,
    actions: VideoActions,
    modifier: Modifier = Modifier,
    portrait: Boolean = false,
    showChannel: Boolean = true,
    state: LazyGridState = rememberLazyGridState(),
    restoreFocusKey: String? = null,
    /** Full width under the last tile (a channel page's "Load older"). */
    footer: (@Composable () -> Unit)? = null,
    /** Phones' choice for landscape tiles (decision 36); Shorts and TVs ignore it. */
    layout: VideoLayout = VideoLayout.LARGE,
    /** Without a [restoreFocusKey], focus goes to the first tile (TV). */
    focusFirst: Boolean = false,
) {
    val dims = LocalDims.current
    val restore = remember { FocusRequester() }
    // Once per entry into composition: after that, focus is the user's.
    var pending by remember { mutableStateOf(restoreFocusKey != null || focusFirst) }
    val target = restoreFocusKey ?: if (focusFirst && items.itemCount > 0) items.peek(0)?.tileKey() else null

    LaunchedEffect(target, items.itemCount) {
        val key = target ?: return@LaunchedEffect
        if (!pending) return@LaunchedEffect
        // Waits for the rows to arrive; the effect reruns as the count changes.
        val index = (0 until items.itemCount).firstOrNull { items.peek(it)?.tileKey() == key } ?: return@LaunchedEffect
        if (state.layoutInfo.visibleItemsInfo.none { it.index == index }) state.scrollToItem(index)
        // The tile is attached a frame or more after it was scrolled to, and the screen may
        // still be coming in: try for a moment, frame by frame, until focus actually lands.
        if (restore.focusWhenAttached(RESTORE_FRAMES)) pending = false
    }

    val shape = if (portrait || LocalIsTv.current) VideoLayout.LARGE else layout
    val spacing = shape.spacing(dims)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (portrait) dims.shortTileMinWidth else shape.minWidth(dims)),
        state = state,
        // Back on a TV: scrolled down, to the first tile; at the top, onto the rail.
        modifier = modifier.fillMaxSize().tvBackToTop(state),
        contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, top = 8.dp, bottom = listEnd()),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(shape.rowSpacing(dims)),
    ) {
        items(count = items.itemCount, key = items.itemKey { it.tileKey() }) { i ->
            val row = items[i]
            if (row == null) {
                Box(Modifier)
            } else if (shape == VideoLayout.LIST) {
                VideoListItem(row, onClick = { actions.play(row) }, onMenu = { actions.menu(row) }, showChannel = showChannel)
            } else {
                VideoTile(
                    row = row,
                    onClick = { actions.play(row) },
                    onMenu = { actions.menu(row) },
                    modifier = if (row.tileKey() == target) Modifier.focusRequester(restore) else Modifier,
                    portrait = portrait,
                    showChannel = showChannel,
                    onFocusSettled = { actions.prefetch(row) },
                    compact = shape == VideoLayout.GRID,
                )
            }
        }
        if (footer != null) item(key = "footer", span = { GridItemSpan(maxLineSpan) }) { footer() }
    }
}

/** The narrowest a tile gets in this layout; the grid fits as many as it can. */
fun VideoLayout.minWidth(dims: Dims): Dp = when (this) {
    VideoLayout.GRID -> 150.dp
    // A row needs about this much to keep three lines of title beside the picture.
    VideoLayout.LIST -> 340.dp
    VideoLayout.LARGE -> dims.tileMinWidth
}

fun VideoLayout.spacing(dims: Dims): Dp = if (this == VideoLayout.LARGE) dims.gridSpacing else 12.dp

fun VideoLayout.rowSpacing(dims: Dims): Dp = if (this == VideoLayout.LIST) 14.dp else spacing(dims) + 4.dp
