package com.xblackbytesx.slopstream.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * The focus look on TV: a slight lift and an accent ring, animated in the draw phase only so a
 * fast D-pad scroll never recomposes the grid. On touch devices it does nothing.
 */
@Composable
fun Modifier.focusLift(interaction: MutableInteractionSource, shape: Shape, scale: Float = 1.05f): Modifier {
    if (!LocalIsTv.current) return this
    val focused by interaction.collectIsFocusedAsState()
    return liftAndRing(focused, shape, scale)
}

/**
 * The same look for controls whose interaction source is their own (Material buttons, chips,
 * icon buttons): put it on the control's modifier, and it follows focus anywhere inside.
 */
@Composable
fun Modifier.tvFocusRing(shape: Shape = CircleShape, scale: Float = 1.06f, color: Color = Palette.Accent): Modifier {
    if (!LocalIsTv.current) return this
    var focused by remember { mutableStateOf(false) }
    return this.onFocusChanged { focused = it.hasFocus }.liftAndRing(focused, shape, scale, color)
}

@Composable
private fun Modifier.liftAndRing(focused: Boolean, shape: Shape, scale: Float, color: Color = Palette.Accent): Modifier {
    val s by animateFloatAsState(if (focused) scale else 1f, spring(stiffness = 600f), label = "lift")
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .then(if (focused) Modifier.border(2.5.dp, color, shape) else Modifier)
}

/**
 * For a control filled with the accent: an accent ring and the accent focus tint would vanish
 * into it (and wash out its label), so on TV it gets a white ring and no tint.
 */
@Composable
fun AccentFilled(content: @Composable () -> Unit) {
    if (LocalIsTv.current) CompositionLocalProvider(LocalRippleConfiguration provides null, content = content) else content()
}

/**
 * What a TV screen knows about the rail beside it. [railFocused]: the rail holds focus now;
 * [topLevel]: the screen has a rail item, which [focusRail] moves focus to.
 */
class TvChrome(val railFocused: Boolean, val topLevel: Boolean, val focusRail: () -> Unit)

/** Null off TV and while the rail is hidden (the player). */
val LocalTvChrome = compositionLocalOf<TvChrome?> { null }

/**
 * Back on a scrolled TV list goes to its top first ([toTop] scrolls and focuses the first
 * item). At the top it stands aside: a top-level screen's Back then goes onto the rail (see
 * AppChrome), any other screen closes. Off while the rail has focus. [atTop]: the list shows
 * its first item.
 */
@Composable
fun TvBackLadder(atTop: Boolean, toTop: suspend () -> Unit) {
    if (!LocalIsTv.current) return
    val chrome = LocalTvChrome.current
    val scope = rememberCoroutineScope()
    BackHandler(enabled = !atTop && chrome?.railFocused != true) {
        scope.launch { runCatching { toTop() } }
    }
}

/** [TvBackLadder] for a lazy grid; goes on the grid's modifier. */
@Composable
fun Modifier.tvBackToTop(state: LazyGridState): Modifier {
    val atTop by remember(state) { derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 } }
    return backToTop(atTop) { state.scrollToItem(0) }
}

/** [TvBackLadder] for a lazy list; goes on the list's modifier. */
@Composable
fun Modifier.tvBackToTop(state: LazyListState): Modifier {
    val atTop by remember(state) { derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 } }
    return backToTop(atTop) { state.scrollToItem(0) }
}

/** Scrolls to the top, then focuses the list's first focusable item (Enter picks it). */
@Composable
private fun Modifier.backToTop(atTop: Boolean, scroll: suspend () -> Unit): Modifier {
    if (!LocalIsTv.current) return this
    val top = remember { FocusRequester() }
    TvBackLadder(atTop) {
        scroll()
        top.focusWhenAttached()
    }
    return focusRequester(top)
}

/**
 * Focus [this] as soon as it is attached: an item just scrolled to, or a screen still coming
 * in, takes a frame or more. Gives up after [frames]; true when focus landed.
 */
suspend fun FocusRequester.focusWhenAttached(frames: Int = 20): Boolean {
    repeat(frames) {
        withFrameNanos { }
        if (runCatching { requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return true
    }
    return false
}

/**
 * For a one-line text field on TV: Up and Down leave it (and put the keyboard away). Compose
 * keeps them for the cursor otherwise, and the remote can't get past the field.
 */
@Composable
fun Modifier.tvLeavesOnUpDown(): Modifier {
    if (!LocalIsTv.current) return this
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val direction = when (e.key) {
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionUp -> FocusDirection.Up
            else -> return@onPreviewKeyEvent false
        }
        keyboard?.hide()
        focus.moveFocus(direction)
        true
    }
}
