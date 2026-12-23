package com.xblackbytesx.slopstream.ui

import com.xblackbytesx.slopstream.floatplane.FloatplaneMapping
import com.xblackbytesx.slopstream.ui.components.shareLink
import com.xblackbytesx.slopstream.youtube.YoutubeIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareLinkTest {
    @Test
    fun everyServiceSharesItsOwnAddress() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ", shareLink("yt", "dQw4w9WgXcQ"))
        assertEquals("https://www.youtube.com/shorts/dQw4w9WgXcQ", shareLink("yt", "dQw4w9WgXcQ", short = true))
        assertEquals("https://www.floatplane.com/post/abc", shareLink("fp", "abc"))
        assertEquals("https://www.sauceplus.com/post/abc", shareLink("sp", "abc"))
    }

    @Test
    fun aFloatplaneLivestreamHasNoAddressToShare() {
        assertNull(shareLink("fp", FloatplaneMapping.liveId("creator")))
    }

    @Test
    fun aSharedYoutubeLinkOpensInSlopstreamToo() {
        for (short in listOf(false, true)) assertEquals("dQw4w9WgXcQ", YoutubeIds.videoIdFrom(shareLink("yt", "dQw4w9WgXcQ", short)!!))
    }
}
