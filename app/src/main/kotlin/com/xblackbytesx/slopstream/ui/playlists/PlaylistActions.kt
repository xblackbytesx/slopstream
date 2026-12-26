package com.xblackbytesx.slopstream.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.PlaylistRepository
import com.xblackbytesx.slopstream.data.db.FAVORITES
import com.xblackbytesx.slopstream.data.db.PlaylistSummary
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.components.ListRow
import com.xblackbytesx.slopstream.ui.components.MenuItem
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.focusWhenAttached
import com.xblackbytesx.slopstream.ui.components.tvFocusRing
import com.xblackbytesx.slopstream.ui.components.tvLeavesOnUpDown
import com.xblackbytesx.slopstream.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the built-in playlist is called; "favorite" alone is a channel's star. The website says the same. */
const val FAVORITES_TITLE = "Favorite videos"

val PlaylistSummary.isFavorites: Boolean get() = id == FAVORITES
val PlaylistSummary.label: String get() = if (isFavorites) FAVORITES_TITLE else title

/** The open "Save to playlist": the video, the playlists of its service, and which it is in. */
data class SaveSheet(val row: VideoRow, val playlists: List<PlaylistSummary>, val containing: Set<String>)

/** Saving a video to the user's playlists, from any screen's video menu or the player (decision 39). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistActions @Inject constructor(private val playlists: PlaylistRepository) : ViewModel() {
    private val target = MutableStateFlow<VideoRow?>(null)

    val sheet: StateFlow<SaveSheet?> = target.flatMapLatest { row ->
        if (row == null) flowOf(null)
        else combine(playlists.observe(SourceKey.fromId(row.source)), playlists.containing(row.source, row.remoteId)) { all, into -> SaveSheet(row, all, into) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun open(row: VideoRow) { target.value = row }
    fun dismiss() { target.value = null }

    /** Written at once: closing the sheet, however, keeps what was ticked. */
    fun set(playlistId: String, on: Boolean) {
        val row = target.value ?: return
        viewModelScope.launch { playlists.setIn(row, playlistId, on) }
    }

    /** A new playlist with the video in it. */
    fun create(title: String) {
        val row = target.value ?: return
        viewModelScope.launch { playlists.create(row.source, title)?.let { playlists.setIn(row, it, on = true) } }
    }

    fun toggleFavorite(row: VideoRow, onDone: () -> Unit = {}) {
        viewModelScope.launch { playlists.toggleFavorite(row); onDone() }
    }

    fun remove(row: VideoRow, playlistId: String) {
        viewModelScope.launch { playlists.setIn(row, playlistId, on = false) }
    }
}

/** Shows "Save to playlist" while [PlaylistActions.sheet] is open. [onClosed]: marks may have changed. */
@Composable
fun SaveSheetHost(actions: PlaylistActions, onClosed: () -> Unit = {}) {
    val sheet by actions.sheet.collectAsStateWithLifecycle()
    val s = sheet ?: return
    SaveSheetDialog(s, actions::set, actions::create, onDismiss = { actions.dismiss(); onClosed() })
}

/** A tick per playlist, and a new one made in place. Stateless, so tests can show it. */
@Composable
fun SaveSheetDialog(sheet: SaveSheet, onSet: (String, Boolean) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    var naming by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(380.dp).background(Palette.Surface, RoundedCornerShape(20.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Save to playlist", style = MaterialTheme.typography.titleMedium)
            Text(sheet.row.title, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sheet.playlists.forEachIndexed { i, p ->
                    val on = p.id in sheet.containing
                    ListRow(
                        modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(on)
                        },
                        onClick = { onSet(p.id, !on) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
                                tint = if (on) Palette.Accent else Palette.TextDim, modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(p.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${p.videos}", style = MaterialTheme.typography.labelMedium, color = Palette.TextDim)
                        }
                    }
                }
                MenuItem(Icons.Filled.Add, "New playlist") { naming = true }
            }
            SecondaryButton("Done", onDismiss, Modifier.align(Alignment.End))
        }
    }
    LaunchedEffect(Unit) { first.focusWhenAttached() }
    if (naming) {
        NamePlaylistDialog("New playlist", "Create and save", onDone = { onCreate(it); naming = false }, onDismiss = { naming = false })
    }
}

/** Naming a playlist, new or renamed. */
@Composable
fun NamePlaylistDialog(heading: String, action: String, initial: String = "", onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    val done = { if (name.isNotBlank()) onDone(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(PlaylistRepository.MAX_TITLE) },
                singleLine = true,
                label = { Text("Name") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                modifier = Modifier.fillMaxWidth().focusRequester(field).tvLeavesOnUpDown(),
            )
        },
        confirmButton = { TextButton(onClick = done, enabled = name.isNotBlank(), modifier = Modifier.tvFocusRing()) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.tvFocusRing()) { Text("Cancel") } },
        containerColor = Palette.Surface,
    )
    LaunchedEffect(Unit) { field.focusWhenAttached() }
}
