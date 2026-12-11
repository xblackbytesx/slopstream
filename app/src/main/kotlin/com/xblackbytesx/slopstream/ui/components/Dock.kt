package com.xblackbytesx.slopstream.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xblackbytesx.slopstream.ui.theme.Palette

/**
 * How much of the bottom of the screen the phone's dock covers (decision 36). Lists run under
 * the dock and add this to their bottom padding, so their last row scrolls clear of it.
 * Zero on TV and wherever the dock is hidden.
 */
val LocalDockInset = staticCompositionLocalOf { 0.dp }

/** A list's bottom padding: its own [extra] plus the dock it runs under. */
@Composable
@ReadOnlyComposable
fun listEnd(extra: Dp = 32.dp): Dp = extra + LocalDockInset.current

/** One of the dock's tabs. */
data class DockTab(val label: String, val icon: ImageVector)

/**
 * The phone's footer (decision 36): [above] (the mini player) and a compact row of tabs over a
 * black shade that fades up from nothing, never solid, so the list shows faintly through to
 * the edge. Black in both themes: the shade is what makes the labels readable, not a bar.
 * The current tab is white and bold with an accent icon; the rest are dim. Each tab is a
 * selectable tab for TalkBack with its slot's full width.
 */
@Composable
fun Dock(
    tabs: List<DockTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    above: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().drawBehind {
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0f),
                    0.35f to Color.Black.copy(alpha = 0.7f),
                    1f to Color.Black.copy(alpha = 0.95f),
                ),
            )
        },
    ) {
        // Room for the fade to start above the first thing in the dock.
        Column(Modifier.padding(top = 20.dp)) { above() }
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(60.dp).selectableGroup(),
        ) {
            tabs.forEachIndexed { i, t ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, null, Modifier.size(24.dp), tint = if (on) Palette.Accent else Palette.TextDim)
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) Palette.Text else Palette.TextDim,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
