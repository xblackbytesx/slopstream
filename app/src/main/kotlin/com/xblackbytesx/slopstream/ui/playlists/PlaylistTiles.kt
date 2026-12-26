package com.xblackbytesx.slopstream.ui.playlists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.xblackbytesx.slopstream.core.ChannelPlaylist
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.db.PlaylistSummary
import com.xblackbytesx.slopstream.ui.components.focusLift
import com.xblackbytesx.slopstream.ui.components.focusWhenAttached
import com.xblackbytesx.slopstream.ui.components.listEnd
import com.xblackbytesx.slopstream.ui.components.tvBackToTop
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette
import com.xblackbytesx.slopstream.youtube.YoutubeIds

/** What a card shows, whoever made the playlist. */
data class PlaylistCard(
    val id: String,
    val title: String,
    /** Null when the service does not say. */
    val videos: Long?,
    val coverUrl: String?,
    /** When [coverUrl] is missing or does not load. */
    val fallbackUrl: String? = null,
    val favorites: Boolean = false,
)

fun PlaylistSummary.toCard(source: SourceKey): PlaylistCard {
    val fallback = coverId?.takeIf { source == SourceKey.YOUTUBE }?.let { YoutubeIds.thumbnail(it, YoutubeIds.ThumbSize.HIGH) }
    return PlaylistCard(id, label, videos.toLong(), coverUrl ?: fallback, fallback, favorites = isFavorites)
}

fun ChannelPlaylist.toCard() = PlaylistCard(remoteId, title, videoCount, thumbnailUrl)

/**
 * Playlists as cards: the user's own, or a channel's. On a TV the one last opened gets focus
 * back when the screen returns.
 */
@Composable
fun PlaylistGrid(
    cards: List<PlaylistCard>,
    onOpen: (PlaylistCard) -> Unit,
    modifier: Modifier = Modifier,
    /** Long-press; null for a channel's, which are not ours to change. */
    onMenu: ((PlaylistCard) -> Unit)? = null,
    state: LazyGridState = rememberLazyGridState(),
    /** Full width under the last card. */
    footer: (@Composable () -> Unit)? = null,
) {
    val dims = LocalDims.current
    val isTv = LocalIsTv.current
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val restore = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv && opened != null) restore.focusWhenAttached() }
    LazyVerticalGrid(
        // Two to a row on a phone: a name and a count need no more.
        columns = GridCells.Adaptive(if (isTv) dims.tileMinWidth else 150.dp),
        state = state,
        modifier = modifier.fillMaxSize().tvBackToTop(state),
        contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, top = 8.dp, bottom = listEnd()),
        horizontalArrangement = Arrangement.spacedBy(if (isTv) dims.gridSpacing else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv) dims.gridSpacing + 4.dp else 16.dp),
    ) {
        items(cards, key = { it.id }) { c ->
            PlaylistTile(
                c,
                onClick = { opened = c.id; onOpen(c) },
                onMenu = onMenu?.let { menu -> { menu(c) } },
                modifier = if (c.id == opened) Modifier.focusRequester(restore) else Modifier,
            )
        }
        if (footer != null) item(key = "footer", span = { GridItemSpan(maxLineSpan) }) { footer() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistTile(card: PlaylistCard, onClick: () -> Unit, onMenu: (() -> Unit)?, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(if (LocalIsTv.current) LocalDims.current.corner else 10.dp)
    Column(
        modifier
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onMenu)
            .onKeyEvent { e ->
                if (onMenu != null && e.type == KeyEventType.KeyUp && e.key == Key.Menu) { onMenu(); true } else false
            },
    ) {
        Column(Modifier.fillMaxWidth().focusLift(interaction, shape), horizontalAlignment = Alignment.CenterHorizontally) {
            // The edge of a second card behind it: a pile, not one video.
            Box(Modifier.fillMaxWidth(0.88f).height(4.dp).background(Palette.SurfaceHigh, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)))
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Palette.SurfaceHigh)) {
                var url by remember(card.coverUrl, card.fallbackUrl) { mutableStateOf(card.coverUrl) }
                val icon = if (card.favorites) Icons.Filled.Favorite else Icons.AutoMirrored.Filled.PlaylistPlay
                if (url == null) {
                    Icon(icon, null, tint = Palette.TextFaint, modifier = Modifier.align(Alignment.Center).size(36.dp))
                } else {
                    AsyncImage(
                        model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        onError = { url = card.fallbackUrl.takeIf { it != url } },
                    )
                }
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Palette.Scrim, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    card.videos?.let { Text("$it", style = MaterialTheme.typography.labelSmall, color = Color.White) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(card.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
