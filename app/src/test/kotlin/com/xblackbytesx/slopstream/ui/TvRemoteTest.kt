package com.xblackbytesx.slopstream.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xblackbytesx.slopstream.ui.components.tvBackToTop
import com.xblackbytesx.slopstream.ui.components.tvLeavesOnUpDown
import com.xblackbytesx.slopstream.ui.nav.AppChrome
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Reaching everything with a remote (2026-11-28): the rail lands on the screen shown and gives
 * the tile back, and Back climbs one step at a time (top of the list, rail, Videos, out).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvRemoteTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    // The rail's order: Search, Videos, Shorts, Watch later, History, Downloads, Subscriptions, Settings.
    private val videos = 1
    private val settings = 7

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    /** Two spots on a screen: one at the top, one level with the bottom of the rail. */
    private fun twoSpots(current: Int) {
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                AppChrome(current = current, onSelect = {}) { modifier ->
                    Column(modifier) {
                        Text("Top", Modifier.testTag("top").focusable())
                        Box(Modifier.height(380.dp))
                        Text("Bottom", Modifier.testTag("bottom").focusable())
                    }
                }
            }
        }
    }

    @Test
    fun leftLandsOnTheShownScreensRailItem() {
        twoSpots(current = videos)
        val bottom = rule.onNodeWithTag("bottom")
        bottom.requestFocus()
        bottom.performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNodeWithContentDescription("Videos").assertIsFocused()
    }

    @Test
    fun rightFromTheRailGivesBackTheSpotYouLeft() {
        twoSpots(current = videos)
        val bottom = rule.onNodeWithTag("bottom")
        bottom.requestFocus()
        bottom.performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNodeWithContentDescription("Videos").performKeyInput { pressKey(Key.DirectionRight) }
        bottom.assertIsFocused()
    }

    /**
     * Settings scrolled down, inside a real NavHost (whose own Back would pop to Videos):
     * Back goes to the top of the list, then onto the rail, then to Videos.
     */
    @Test
    fun backClimbsToTheTopThenTheRailThenVideos() {
        lateinit var list: LazyListState
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                val nav = rememberNavController()
                val entry by nav.currentBackStackEntryAsState()
                val current = when (entry?.destination?.route) {
                    "settings" -> settings
                    "videos" -> videos
                    else -> -1
                }
                AppChrome(
                    current = current,
                    onSelect = { i ->
                        nav.navigate(if (i == videos) "videos" else "settings") {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                ) { modifier ->
                    NavHost(nav, startDestination = "videos", modifier = modifier) {
                        composable("videos") { Text("Videos screen", Modifier.testTag("videos").focusable()) }
                        composable("settings") {
                            list = rememberLazyListState()
                            LazyColumn(Modifier.fillMaxSize().tvBackToTop(list), state = list) {
                                items(60) { i -> Text("Row $i", Modifier.testTag("row$i").focusable()) }
                            }
                        }
                    }
                }
            }
        }
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitForIdle()
        rule.runOnUiThread { kotlinx.coroutines.runBlocking { list.scrollToItem(40) } }
        rule.waitForIdle()
        rule.onNodeWithTag("row40").requestFocus()

        back()
        rule.onNodeWithTag("row0").assertIsFocused()
        assertEquals(0, list.firstVisibleItemIndex)

        back()
        rule.onNodeWithContentDescription("Settings").assertIsFocused()

        back()
        rule.onNodeWithTag("videos").assertExists()
        rule.onNodeWithContentDescription("Videos").assertIsFocused()
    }

    @Test
    fun upAndDownLeaveATextFieldOnTv() {
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                Column {
                    Text("Above", Modifier.testTag("above").focusable())
                    OutlinedTextField(value = "abc", onValueChange = {}, singleLine = true, modifier = Modifier.testTag("field").tvLeavesOnUpDown())
                    Text("Below", Modifier.testTag("below").focusable())
                }
            }
        }
        val field = rule.onNodeWithTag("field")
        field.performClick()
        field.requestFocus()
        field.performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNodeWithTag("below").assertIsFocused()
        field.performClick()
        field.requestFocus()
        field.performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithTag("above").assertIsFocused()
        rule.onNodeWithText("abc").assertExists()
    }
}
