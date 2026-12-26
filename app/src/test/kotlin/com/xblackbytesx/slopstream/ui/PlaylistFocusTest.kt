package com.xblackbytesx.slopstream.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.xblackbytesx.slopstream.data.db.PlaylistSummary
import com.xblackbytesx.slopstream.sampleRows
import com.xblackbytesx.slopstream.ui.playlists.SaveSheet
import com.xblackbytesx.slopstream.ui.playlists.SaveSheetDialog
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Save to playlist" with a remote: it opens on the first playlist, and OK ticks
 * and unticks. Naming a new one is not driven here: a text field in an AlertDialog never goes
 * idle under Robolectric (a bare one does not either); PlaylistsTest covers making one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class PlaylistFocusTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun okTicksAndUnticksWhatHasFocus() {
        val lists = listOf(PlaylistSummary("favorites", "", 0, null, null), PlaylistSummary("p1", "Bikes", 3, null, null))
        var sheet by mutableStateOf(SaveSheet(sampleRows[0], lists, emptySet()))
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                SaveSheetDialog(
                    sheet,
                    onSet = { id, on -> sheet = sheet.copy(containing = if (on) sheet.containing + id else sheet.containing - id) },
                    onCreate = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        val favorites = rule.onNode(isToggleable() and hasText("Favorite videos"))
        favorites.assertIsFocused().assertIsOff()
        favorites.performKeyInput { pressKey(Key.DirectionCenter) }
        favorites.assertIsOn()
        favorites.performKeyInput { pressKey(Key.DirectionCenter) }
        favorites.assertIsOff()
        favorites.performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNode(isToggleable() and hasText("Bikes")).assertIsFocused()
    }
}
