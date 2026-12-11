package com.xblackbytesx.slopstream.ui.settings

import com.xblackbytesx.slopstream.ui.components.listEnd

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xblackbytesx.slopstream.playback.PlaybackLog
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.Palette

/** [PlaybackLog], newest first, to share when background audio stopped with the screen off. */
@Composable
fun PlaybackLogScreen() {
    val lines by PlaybackLog.lines.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dims = LocalDims.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, bottom = listEnd(40.dp)),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { ScreenHeader("Background playback log", modifier = Modifier.padding(start = 0.dp)) }
        item {
            Text(
                "What background audio did, newest first: the service, the screen, the player. When audio stops with the " +
                    "screen off, share this right after. No titles or video ids are kept.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextDim,
            )
        }
        if (lines.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Share", {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
                        context.startActivity(Intent.createChooser(send, "Background playback log"))
                    }, icon = Icons.Filled.Share)
                    SecondaryButton("Clear", PlaybackLog::clear, icon = Icons.Filled.DeleteSweep)
                }
            }
        }
        items(lines.asReversed()) { line ->
            Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = Palette.TextDim)
        }
    }
}
