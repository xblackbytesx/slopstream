package com.xblackbytesx.slopstream.ui

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.xblackbytesx.slopstream.sampleRows
import com.xblackbytesx.slopstream.ui.components.VideoMenuActions
import com.xblackbytesx.slopstream.ui.components.VideoMenuDialog
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Share in the long-press menu (decision 37), on a phone lying down, where the menu is taller than the screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w800dp-h360dp-land")
class VideoMenuShareTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val row = sampleRows.first()

    private fun menu(isTv: Boolean, onDismiss: () -> Unit = {}) = rule.setContent {
        SlopstreamTheme(isTv = isTv) {
            VideoMenuDialog(row, VideoMenuActions({}, {}, {}, openChannel = {}, comments = {}, playOn = {}), onDismiss)
        }
    }

    @Test
    fun aPhoneSharesTheLink() {
        var closed = false
        menu(isTv = false) { closed = true }
        rule.onNodeWithText("Share").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(closed)
        val sheet = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, sheet.action)
        assertTrue("no picture-in-picture", sheet.flags and Intent.FLAG_ACTIVITY_NO_USER_ACTION != 0)
        val send = sheet.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("https://youtu.be/${row.remoteId}", send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(row.title, send.getStringExtra(Intent.EXTRA_SUBJECT))
    }

    @Test
    fun aTvHasNoShare() {
        menu(isTv = true)
        rule.onAllNodesWithText("Play").assertCountEquals(1)
        rule.onAllNodesWithText("Share").assertCountEquals(0)
    }
}
