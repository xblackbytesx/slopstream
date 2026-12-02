package com.xblackbytesx.slopstream.ui.player

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import com.xblackbytesx.slopstream.ui.comments.CommentNode
import com.xblackbytesx.slopstream.ui.comments.CommentsState
import com.xblackbytesx.slopstream.ui.comment
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The remote stays in the player's side panel on TV (2026-12-02): Down through the comments,
 * past the bottom of the screen where the player's controls sit, and sideways, never leave it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class PanelFocusTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun downAndSidewaysNeverLeaveThePanel() {
        var controlFocused = false
        val state = CommentsState(nodes = (1..30).map { CommentNode(comment("c$it")) }, started = true)
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                val input = LocalInputModeManager.current
                SideEffect { input.requestInputMode(InputMode.Keyboard) }
                Box(Modifier.fillMaxSize()) {
                    // Where the player's controls sit: across the bottom, under the panel too.
                    Text(
                        "Control",
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().height(60.dp).testTag("control")
                            .onFocusChanged { if (it.isFocused) controlFocused = true }.focusable(),
                    )
                    VideoPanelContent(
                        tab = PanelTab.COMMENTS, onTab = {}, header = PanelHeader("Title", ""), description = emptyList(),
                        comments = state, onMoreComments = {}, onReplies = {}, onMoreReplies = {},
                        isTv = true, onSeek = {}, onClose = {}, modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
        rule.waitForIdle()
        val focused = rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
        repeat(80) {
            focused.performKeyInput { pressKey(Key.DirectionDown) }
            rule.waitForIdle()
        }
        assertFalse("Down left the panel for the controls", controlFocused)
        focused.performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        assertFalse("Left left the panel", controlFocused)
        // It got to the end of the list on the way.
        rule.onNodeWithText("Comment c30").assertExists()
    }
}
