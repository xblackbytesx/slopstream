package com.xblackbytesx.slopstream.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.PagesState
import com.xblackbytesx.slopstream.ui.components.ActionIcon
import com.xblackbytesx.slopstream.ui.components.EmptyState
import com.xblackbytesx.slopstream.ui.components.HeldKeyGuard
import com.xblackbytesx.slopstream.ui.components.LoadMore
import com.xblackbytesx.slopstream.ui.components.MenuItem
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.ServiceBar
import com.xblackbytesx.slopstream.ui.components.focusWhenAttached
import com.xblackbytesx.slopstream.ui.components.tvFocusRing
import com.xblackbytesx.slopstream.ui.feed.ListNav
import com.xblackbytesx.slopstream.ui.feed.VideoListScreen
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette

/** The user's own playlists on the service shown (decision 39). */
@Composable
fun PlaylistsScreen(open: (SourceKey, PlaylistCard) -> Unit, signIn: (SourceKey) -> Unit, vm: PlaylistsViewModel = hiltViewModel()) {
    val service by vm.service.collectAsStateWithLifecycle()
    val shown by vm.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<PlaylistCard?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Playlists", actions = { SecondaryButton("New", { creating = true }, icon = Icons.Filled.Add) })
        ServiceBar(service, vm::selectService, signIn)
        val s = shown ?: return@Column
        PlaylistGrid(
            s.cards,
            onOpen = { open(s.source, it) },
            onMenu = { if (!it.favorites) menuFor = it },
            footer = if (s.cards.any { (it.videos ?: 0) > 0 }) null else ({ PlaylistsHint() }),
        )
    }
    if (creating) {
        NamePlaylistDialog("New playlist", "Create", onDone = { vm.create(it); creating = false }, onDismiss = { creating = false })
    }
    menuFor?.let { c ->
        PlaylistMenu(c.title, onRename = { vm.rename(c.id, it) }, onDelete = { vm.delete(c.id) }, onDismiss = { menuFor = null })
    }
}

/** Until something is saved: how to. */
@Composable
fun PlaylistsHint() {
    Text(
        if (LocalIsTv.current) "Hold OK on any video, or press the menu button, to favorite it or save it to a playlist."
        else "Long-press any video to favorite it or save it to a playlist.",
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.TextDim,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
    )
}

/** Rename and Delete, for one of the user's playlists. */
@Composable
fun PlaylistMenu(title: String, onRename: (String) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    when {
        renaming -> NamePlaylistDialog("Rename playlist", "Rename", initial = title, onDone = { onRename(it); onDismiss() }, onDismiss = onDismiss)
        deleting -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete “$title”?") },
            text = { Text("Only the playlist goes, on all your synced devices. Its videos stay everywhere else you saved them.") },
            confirmButton = { TextButton(modifier = Modifier.tvFocusRing(), onClick = { onDelete(); onDismiss() }) { Text("Delete") } },
            dismissButton = { TextButton(modifier = Modifier.tvFocusRing(), onClick = onDismiss) { Text("Cancel") } },
            containerColor = Palette.Surface,
        )
        else -> {
            val first = remember { FocusRequester() }
            val guard = remember { HeldKeyGuard() }
            Dialog(onDismissRequest = onDismiss) {
                Column(
                    Modifier
                        .onPreviewKeyEvent { guard.consumes(it.type, it.nativeKeyEvent.repeatCount) }
                        .width(380.dp).background(Palette.Surface, RoundedCornerShape(20.dp)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MenuItem(Icons.Filled.Edit, "Rename", Modifier.focusRequester(first)) { renaming = true }
                    MenuItem(Icons.Filled.Delete, "Delete playlist") { deleting = true }
                }
            }
            LaunchedEffect(Unit) { first.focusWhenAttached() }
        }
    }
}

/** The videos of one of the user's playlists. [onGone]: it was deleted, here or on another device. */
@Composable
fun OwnPlaylistScreen(nav: ListNav, onGone: () -> Unit, vm: OwnPlaylistViewModel = hiltViewModel()) {
    val title by vm.title.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(title == null) { if (title == null) onGone() }
    VideoListScreen(
        title = title.orEmpty(),
        items = vm.items.collectAsLazyPagingItems(),
        refresh = null,
        vm = vm,
        nav = nav,
        focusFirst = true,
        // Favorite videos: the menu's heart takes a video out already.
        inPlaylist = vm.route.id.takeUnless { vm.isFavorites },
        headerActions = { if (!vm.isFavorites) ActionIcon(Icons.Filled.MoreVert, "Rename or delete", { menu = true }) },
        empty = { EmptyState("No videos yet", "Long-press a video, or press the menu button on the remote, and choose Save to playlist.") },
    )
    if (menu) PlaylistMenu(title.orEmpty(), onRename = vm::rename, onDelete = vm::delete, onDismiss = { menu = false })
}

/** The videos of a playlist a channel made, as the service orders them. */
@Composable
fun ChannelPlaylistScreen(nav: ListNav, vm: ChannelPlaylistViewModel = hiltViewModel()) {
    val pages by vm.pages.collectAsStateWithLifecycle()
    // Back from the player: how far it got shows on the tile.
    LifecycleResumeEffect(Unit) {
        vm.marksChanged()
        onPauseOrDispose { }
    }
    VideoListScreen(
        title = vm.route.title,
        status = "Playlist by ${vm.route.channelName}",
        items = vm.items.collectAsLazyPagingItems(),
        refresh = null,
        vm = vm,
        nav = nav,
        focusFirst = true,
        // Its videos can be of channels that are not followed, whose pages would be empty.
        channelLink = false,
        footer = { PagesFooter(pages, "videos", vm::more) },
        empty = {
            val error = pages.error
            if (error != null) EmptyState("Could not load the playlist", error)
            else EmptyState("Nothing here", "This playlist has no videos you can watch.")
        },
    )
}

@Composable
fun PagesFooter(pages: PagesState<*>, what: String, onLoad: () -> Unit) = LoadMore(
    label = when {
        pages.loading -> "Loading…"
        pages.done -> "That's everything"
        pages.error != null -> "Try again"
        else -> "Load more $what"
    },
    loading = pages.loading, done = pages.done, error = pages.error.takeIf { pages.items.isNotEmpty() },
    icon = Icons.Filled.ExpandMore, onLoad = onLoad,
)
