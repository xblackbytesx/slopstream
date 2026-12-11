package com.xblackbytesx.slopstream.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.Palette

/** Screen title row with optional trailing actions and a status line under it. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    status: String? = null,
    actions: @Composable () -> Unit = {},
) {
    val dims = LocalDims.current
    val isTv = LocalIsTv.current
    // Phones: a large, bold title, as CDRack's pages have (decision 36). TV keeps its size.
    val style = if (isTv) MaterialTheme.typography.headlineSmall else PhoneTitle
    Column(modifier.fillMaxWidth().padding(start = dims.gutter, end = dims.gutter, top = if (isTv) 20.dp else 24.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
        }
        if (status != null) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

private val PhoneTitle = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 460.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    AccentFilled {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.tvFocusRing(color = Palette.Text),
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Palette.OnAccent),
        ) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)) }
            Text(text)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.tvFocusRing()) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)) }
        Text(text, color = Palette.Text)
    }
}

/** An icon-only button that shows its focus on TV like everything else does. */
@Composable
fun ActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.tvFocusRing()) {
        Icon(icon, label, tint = if (tint == Color.Unspecified) LocalContentColor.current else tint)
    }
}

/**
 * One of a set of choices (a service, a channel tab, a search option): accent when selected,
 * the TV focus ring when focused.
 */
@Composable
fun ToggleChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, checkWhenSelected: Boolean = false) {
    val shape = RoundedCornerShape(8.dp)
    val chip: @Composable () -> Unit = {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(label) },
            leadingIcon = if (checkWhenSelected && selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null,
            shape = shape,
            modifier = modifier.tvFocusRing(shape, color = if (selected) Palette.Text else Palette.Accent),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Palette.Accent,
                selectedLabelColor = Palette.OnAccent,
                selectedLeadingIconColor = Palette.OnAccent,
            ),
        )
    }
    // A remote needs no touch target: the ring hugs the chip instead of a 48 dp box around it.
    val sized: @Composable () -> Unit = {
        if (LocalIsTv.current) CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp, content = chip) else chip()
    }
    if (selected) AccentFilled(sized) else sized()
}

/** Round channel picture, or its initial when there is none yet. */
@Composable
fun ChannelAvatar(name: String, url: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Palette.SurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = Palette.TextDim)
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A focusable list row for settings-like screens; lifts on TV like the tiles do. */
@Composable
fun ListRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .focusLift(interaction, shape, scale = 1.02f)
            .clip(shape)
            .background(Palette.Surface)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) { content() }
}
