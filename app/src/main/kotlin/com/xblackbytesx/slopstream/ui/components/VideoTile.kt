package com.xblackbytesx.slopstream.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.db.DownloadState
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.data.download.Downloads
import com.xblackbytesx.slopstream.ui.downloads.LocalDownloadStates
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.Palette
import com.xblackbytesx.slopstream.youtube.YoutubeIds
import kotlinx.coroutines.delay

/**
 * One video in a grid. Shows what you need to choose without opening it: thumbnail, title,
 * channel, age, length, and how far you got. Watched videos are dimmed, not hidden.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoTile(
    row: VideoRow,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    portrait: Boolean = false,
    showChannel: Boolean = true,
    onFocusSettled: () -> Unit = {},
    /** Two to a row on a phone (decision 36): smaller type and corners. */
    compact: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(if (compact) 10.dp else LocalDims.current.corner)
    LaunchedEffect(focused) {
        if (focused) {
            delay(400)
            onFocusSettled()
        }
    }

    Column(
        modifier
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onMenu)
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp && e.key == Key.Menu) { onMenu(); true } else false
            },
    ) {
        TileThumbnail(
            row,
            Modifier.fillMaxWidth().aspectRatio(if (portrait) 9f / 16f else 16f / 9f).focusLift(interaction, shape),
            shape,
            inset = if (compact) 6.dp else 8.dp,
        )
        Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
        Text(
            row.title,
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            color = if (row.watched == true) Palette.TextDim else Palette.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            listOfNotNull(
                row.channelName.takeIf { showChannel },
                relativeTime(row.publishedAt, approximate = row.dateApproximate).takeUnless { row.dateUnknown },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One video as a row (decision 36, the phone's List layout): the thumbnail on the left, title,
 * channel and age beside it. The same marks on the thumbnail as a tile; long press for the menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoListItem(
    row: VideoRow,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    showChannel: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val watched = row.watched == true
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onMenu),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TileThumbnail(row, Modifier.width(164.dp).aspectRatio(16f / 9f).focusLift(interaction, shape), shape, inset = 4.dp, small = true)
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(
                row.title,
                style = MaterialTheme.typography.labelLarge,
                color = if (watched) Palette.TextDim else Palette.Text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            if (showChannel) {
                Text(row.channelName, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            relativeTime(row.publishedAt, approximate = row.dateApproximate).takeUnless { row.dateUnknown }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint, maxLines = 1)
            }
        }
    }
}

/**
 * The thumbnail with what is known about the video drawn on it: length or LIVE, how far you
 * got, watched, downloaded, favorite, in Watch later. [inset] is the marks' distance from the edges.
 */
@Composable
private fun TileThumbnail(row: VideoRow, modifier: Modifier, shape: Shape, inset: Dp, small: Boolean = false) {
    Box(modifier.clip(shape).background(Palette.SurfaceHigh)) {
        Thumbnail(row)
        val watched = row.watched == true
        if (watched) Box(Modifier.fillMaxSize().background(Color(0x99000000)))
        Badges(row, inset)
        val progress = row.progress()
        if (!watched && progress > 0f) ProgressLine(progress, Modifier.align(Alignment.BottomStart))
        if (watched) {
            Icon(
                Icons.Filled.CheckCircle, contentDescription = "Watched", tint = Palette.Accent,
                modifier = Modifier.align(Alignment.TopStart).padding(inset).size(if (small) 16.dp else 20.dp),
            )
        }
        val download = LocalDownloadStates.current[Downloads.key(row.source, row.remoteId)]
        Row(Modifier.align(Alignment.TopEnd).padding(inset), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            when (download) {
                DownloadState.DONE -> CornerIcon(Icons.Filled.DownloadDone, "Downloaded", Palette.Accent)
                DownloadState.QUEUED, DownloadState.RUNNING -> CornerIcon(Icons.Filled.Download, "Downloading", Color.White)
                else -> Unit
            }
            if (row.favorite) CornerIcon(Icons.Filled.Favorite, "In Favorite videos", Color.White)
            if (row.inWatchLater) CornerIcon(Icons.Filled.WatchLater, "In Watch later", Color.White)
        }
    }
}

@Composable
private fun Thumbnail(row: VideoRow) {
    // hq720/oar2 are missing on some uploads; hqdefault always exists (4:3, cropped to fit).
    // YouTube's only: another service's id means nothing there.
    val fallback = if (row.source == SourceKey.YOUTUBE.id) YoutubeIds.thumbnail(row.remoteId, YoutubeIds.ThumbSize.HIGH) else null
    var url by remember(row.remoteId, row.thumbnailUrl) { mutableStateOf(row.thumbnailUrl ?: fallback) }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        onError = { fallback?.let { url = it } },
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Badges(row: VideoRow, inset: Dp) {
    val kind = runCatching { VideoKind.valueOf(row.kind) }.getOrDefault(VideoKind.VIDEO)
    val label: String?
    val color: Color
    when (kind) {
        VideoKind.LIVE -> { label = if (row.durationSec == null) "LIVE" else formatDuration(row.durationSec); color = if (row.durationSec == null) Palette.Live else Palette.Scrim }
        VideoKind.UPCOMING -> { label = "UPCOMING"; color = Palette.Scrim }
        else -> { label = row.durationSec?.let(::formatDuration); color = Palette.Scrim }
    }
    if (label != null) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(inset)
                .background(color, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun CornerIcon(icon: ImageVector, label: String, tint: Color) {
    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp).background(Palette.Scrim, RoundedCornerShape(50)).padding(2.dp))
}

@Composable
private fun ProgressLine(fraction: Float, modifier: Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .drawWithContent {
                drawRect(Color(0x66FFFFFF))
                drawRect(Palette.Accent, topLeft = Offset.Zero, size = Size(size.width * fraction, size.height))
            },
    )
}

private fun VideoRow.progress(): Float {
    val pos = positionMs ?: return 0f
    val dur = watchDurationMs?.takeIf { it > 0 } ?: durationSec?.times(1000) ?: return 0f
    return (pos.toFloat() / dur).coerceIn(0f, 1f)
}
