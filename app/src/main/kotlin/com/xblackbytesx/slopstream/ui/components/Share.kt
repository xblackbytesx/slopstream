package com.xblackbytesx.slopstream.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.floatplane.FloatplaneMapping
import com.xblackbytesx.slopstream.floatplane.FloatplaneSite
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.youtube.YoutubeIds

/**
 * The public address of a video, for someone without this app: no tracking parameters. Null
 * when it has none we know (a Floatplane livestream).
 */
fun shareLink(source: String, videoId: String, short: Boolean = false): String? = when (val key = SourceKey.fromId(source)) {
    SourceKey.YOUTUBE -> if (short) YoutubeIds.shortUrl(videoId) else YoutubeIds.shareUrl(videoId)
    else -> FloatplaneSite.ALL.firstOrNull { it.key == key }?.let { FloatplaneMapping.postUrl(videoId, it) }
}

/**
 * Opens Android's share sheet with the video's link (decision 37); null where there is nothing
 * to share, or nothing to share to: a TV has no apps for it.
 */
@Composable
fun shareAction(source: String?, videoId: String?, title: String, short: Boolean = false): (() -> Unit)? {
    if (LocalIsTv.current || source == null || videoId == null) return null
    val link = shareLink(source, videoId, short) ?: return null
    val context = LocalContext.current
    return {
        // The link alone is the text, so every app recognizes it; mail takes the title as subject.
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, link)
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TITLE, title)
        // Not the user leaving the app: a playing video must not shrink to picture-in-picture.
        val sheet = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        try {
            context.startActivity(sheet)
        } catch (e: ActivityNotFoundException) {
            // No share sheet on this device: nothing to open.
        }
    }
}
