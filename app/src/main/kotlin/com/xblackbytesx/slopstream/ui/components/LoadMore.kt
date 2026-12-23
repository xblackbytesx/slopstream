package com.xblackbytesx.slopstream.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette

/**
 * The button that ends a grid and loads its next page. It stays in every state, so focus on TV
 * stays put while it loads and after the last page.
 */
@Composable
fun LoadMore(label: String, loading: Boolean, done: Boolean, error: String?, icon: ImageVector, onLoad: () -> Unit) {
    // New tiles land above the button and push it down; on TV, where it holds focus, it comes
    // back into view so the remote can go on (Up reaches the new tiles).
    val view = remember { BringIntoViewRequester() }
    val isTv = LocalIsTv.current
    LaunchedEffect(loading) { if (isTv && !loading) runCatching { view.bringIntoView() } }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).bringIntoViewRequester(view),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim) }
        SecondaryButton(label, { if (!loading && !done) onLoad() }, icon = if (done) null else icon)
    }
}
