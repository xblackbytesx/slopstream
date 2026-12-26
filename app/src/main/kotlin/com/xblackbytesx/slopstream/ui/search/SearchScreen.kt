package com.xblackbytesx.slopstream.ui.search

import com.xblackbytesx.slopstream.ui.components.focusWhenAttached
import com.xblackbytesx.slopstream.ui.components.listEnd

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xblackbytesx.slopstream.ui.components.tvBackToTop
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.xblackbytesx.slopstream.ui.components.tvLeavesOnUpDown
import com.xblackbytesx.slopstream.ui.components.ActionIcon
import com.xblackbytesx.slopstream.ui.components.ToggleChip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xblackbytesx.slopstream.core.Channel
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.PastSearch
import com.xblackbytesx.slopstream.data.db.SubscriptionEntity
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.comments.CommentsGate
import com.xblackbytesx.slopstream.ui.downloads.DownloadActions
import com.xblackbytesx.slopstream.ui.downloads.DownloadSheetHost
import com.xblackbytesx.slopstream.ui.components.ChannelAvatar
import com.xblackbytesx.slopstream.ui.comments.compact
import com.xblackbytesx.slopstream.ui.components.EmptyState
import com.xblackbytesx.slopstream.ui.components.LoadMore
import com.xblackbytesx.slopstream.ui.components.MenuItem
import com.xblackbytesx.slopstream.ui.components.VideoListItem
import com.xblackbytesx.slopstream.ui.components.minWidth
import com.xblackbytesx.slopstream.ui.components.rowSpacing
import com.xblackbytesx.slopstream.ui.components.spacing
import com.xblackbytesx.slopstream.ui.feed.VideoLayoutViewModel
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.ServiceBar
import com.xblackbytesx.slopstream.ui.components.VideoMenuActions
import com.xblackbytesx.slopstream.ui.components.VideoMenuDialog
import com.xblackbytesx.slopstream.ui.components.VideoTile
import com.xblackbytesx.slopstream.ui.components.focusLift
import com.xblackbytesx.slopstream.ui.playlists.PlaylistActions
import com.xblackbytesx.slopstream.ui.playlists.SaveSheetHost
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette

/** Where search results lead. YouTube results always open in the regular player. */
data class SearchNav(
    val play: (VideoRow) -> Unit,
    val playDirect: (VideoRow) -> Unit,
    val openChannel: (VideoRow) -> Unit,
    val openFollowed: (Channel) -> Unit,
    val signIn: (SourceKey) -> Unit = {},
    val comments: (VideoRow) -> Unit = {},
    /** Null without a sync server (decision 28). */
    val playOn: ((VideoRow) -> Unit)? = null,
)

/** What a result tile or row does; [SearchResults] is stateless so tests can render it. */
interface SearchActions {
    fun play(row: VideoRow, global: Boolean)
    fun menu(row: VideoRow, global: Boolean)
    fun prefetch(row: VideoRow)
    fun openChannel(c: Channel)
    fun subscribe(c: Channel)
    /** Looks the query up on the service itself, from "Your channels" too. */
    fun searchAll()
    fun loadMore()
}

@Composable
fun SearchScreen(nav: SearchNav, vm: SearchViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<Pair<VideoRow, Boolean>?>(null) }
    var pastMenu by remember { mutableStateOf<PastSearch?>(null) }
    val commentsGate: CommentsGate = hiltViewModel()
    val downloads: DownloadActions = hiltViewModel()
    val playlists: PlaylistActions = hiltViewModel()
    // The tile last played or opened, focused again when the screen comes back (TV).
    var lastActivated by rememberSaveable { mutableStateOf<String?>(null) }
    val isTv = LocalIsTv.current
    // After a removal the chip that had focus is gone: focus the newest one left (TV).
    val firstPast = remember { FocusRequester() }
    var refocus by remember { mutableIntStateOf(0) }
    LaunchedEffect(refocus) {
        if (refocus == 0 || !isTv) return@LaunchedEffect
        firstPast.focusWhenAttached()
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val actions = remember(vm, nav, keyboard) {
        object : SearchActions {
            override fun play(row: VideoRow, global: Boolean) {
                vm.keep()
                lastActivated = tileKey(row, global)
                if (global) nav.playDirect(row) else nav.play(row)
            }
            override fun menu(row: VideoRow, global: Boolean) {
                vm.keep()
                lastActivated = tileKey(row, global)
                menuFor = row to global
            }
            override fun prefetch(row: VideoRow) = vm.prefetch(row)
            override fun openChannel(c: Channel) {
                vm.keep()
                nav.openFollowed(c)
            }
            override fun subscribe(c: Channel) {
                vm.keep()
                vm.subscribe(c)
            }
            override fun searchAll() {
                keyboard?.hide()
                if (vm.state.value.global) vm.submit() else vm.setLibraryOnly(false)
                // The button pressed is gone now: focus the search it started (TV).
                refocus++
            }
            override fun loadMore() = vm.loadMore()
        }
    }

    val service by vm.service.collectAsStateWithLifecycle()
    val layout by hiltViewModel<VideoLayoutViewModel>().layout.collectAsStateWithLifecycle()
    // A phone opens Search ready to type, once: not again when coming back from a video.
    val field = remember { FocusRequester() }
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!isTv && !opened) field.focusWhenAttached()
        opened = true
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Search")
        ServiceBar(service, vm::selectService, nav.signIn)
        SearchBar(
            query = state.query,
            service = state.service.label.takeIf { state.canSearchGlobal },
            libraryOnly = !state.global,
            onQuery = vm::setQuery,
            onLibraryOnly = vm::setLibraryOnly,
            onSubmit = vm::submit,
            fieldFocus = field,
        )
        // On a phone they make way for what was found; on a TV they stay put under the focus.
        if (isTv || !state.global || state.globalResults == null) {
            RecentSearches(
                state.suggestions, state.query, typing = state.query.isNotBlank(),
                onRun = vm::runAgain, onMenu = { pastMenu = it }, firstFocus = firstPast,
            )
        }
        SearchResults(state, actions, restoreFocusKey = lastActivated.takeIf { isTv }, layout = layout)
    }

    menuFor?.let { (row, global) ->
        VideoMenuDialog(
            row = row,
            actions = VideoMenuActions(
                play = { actions.play(row, global) },
                toggleWatchLater = { vm.toggleWatchLater(row) },
                toggleWatched = { vm.toggleWatched(row) },
                toggleFavorite = { playlists.toggleFavorite(row, vm::marksChanged) },
                saveToPlaylist = { playlists.open(row) },
                // A channel page only knows followed channels' cached videos.
                openChannel = if (global && row.channelId !in state.followed) null else ({ nav.openChannel(row) }),
                comments = if (commentsGate.offers(row.source)) ({ nav.comments(row) }) else null,
                download = downloads.menu(row.source, row.remoteId, row.title),
                playOn = nav.playOn?.takeIf { row.kind != VideoKind.SHORT.name }?.let { send -> { send(row) } },
            ),
            onDismiss = { menuFor = null },
        )
    }
    pastMenu?.let { past ->
        PastSearchMenu(
            past = past,
            service = state.service.label,
            onRun = { vm.runAgain(past) },
            onRemove = { vm.forget(past); refocus++ },
            onClearAll = vm::clearHistory,
            onDismiss = { pastMenu = null },
        )
    }
    DownloadSheetHost(downloads)
    SaveSheetHost(playlists, onClosed = vm::marksChanged)
}

@Composable
fun SearchBar(
    query: String,
    /** The service "All" searches; null for one without a search of its own, which has no scopes. */
    service: String?,
    libraryOnly: Boolean,
    onQuery: (String) -> Unit,
    onLibraryOnly: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    fieldFocus: FocusRequester = remember { FocusRequester() },
) {
    val dims = LocalDims.current
    val isTv = LocalIsTv.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // A text field keeps Up and Down for its cursor; on a remote they must leave the field,
    // or the results can't be reached without the air cursor.
    fun leave(direction: FocusDirection): Boolean {
        keyboard?.hide()
        focus.moveFocus(direction)
        return true
    }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            placeholder = { Text(if (libraryOnly || service == null) "Search your channels" else "Search $service", maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (query.isNotEmpty()) ({ ActionIcon(Icons.Filled.Clear, "Clear", { onQuery("") }) }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                onSubmit()
                if (isTv) leave(FocusDirection.Down) else focus.clearFocus()
            }),
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Palette.Accent,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = Palette.Surface,
                unfocusedContainerColor = Palette.Surface,
            ),
            modifier = modifier.widthIn(max = 640.dp).focusRequester(fieldFocus).tvLeavesOnUpDown(),
        )
    }
    val scopes: @Composable () -> Unit = scopes@{
        if (service == null) return@scopes
        ToggleChip(selected = !libraryOnly, onClick = { onLibraryOnly(false) }, label = "All")
        ToggleChip(selected = libraryOnly, onClick = { onLibraryOnly(true) }, label = "Your channels")
    }
    val spacing = Arrangement.spacedBy(8.dp)
    val padding = Modifier.padding(horizontal = dims.gutter).padding(bottom = 12.dp)
    // One line on a TV; on a phone the field gets the full width and the scopes go under it.
    if (LocalIsTv.current) {
        Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
            field(Modifier.weight(1f))
            scopes()
        }
    } else {
        Column(padding, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            field(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) { scopes() }
        }
    }
}

@Composable
fun SearchResults(
    state: SearchState,
    actions: SearchActions,
    restoreFocusKey: String? = null,
    /** Phones' choice (decision 36), as on every other list; TVs ignore it. */
    layout: VideoLayout = VideoLayout.LARGE,
) {
    val dims = LocalDims.current
    val restore = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (restoreFocusKey == null) return@LaunchedEffect
        // The grid keeps its scroll position itself; the tile is laid out a frame or more later.
        restore.focusWhenAttached()
    }
    val service = state.service.label
    val query = state.query.trim()
    val found = state.globalResults.takeIf { state.global }
    if (query.isEmpty() || (!state.global && state.channels == null)) {
        // Earlier searches say enough on their own.
        if (state.suggestions.isEmpty()) {
            EmptyState(
                if (state.global) "Search $service" else "Search your channels",
                if (state.global) "Find any video or channel." else "Finds the channels you follow, their videos and what you saved to Watch later or a playlist.",
            )
        }
        return
    }
    val gridState = rememberLazyGridState()
    // Another search starts at its top; coming back from a video does not.
    val shownKey = if (state.global) found?.query else "your channels"
    var topFor by rememberSaveable { mutableStateOf(shownKey) }
    LaunchedEffect(shownKey) {
        if (shownKey != topFor) gridState.scrollToItem(0)
        topFor = shownKey
    }
    val shape = if (LocalIsTv.current) VideoLayout.LARGE else layout
    LazyVerticalGrid(
        columns = GridCells.Adaptive(shape.minWidth(dims)),
        state = gridState,
        modifier = Modifier.fillMaxSize().tvBackToTop(gridState),
        contentPadding = PaddingValues(start = dims.gutter, end = dims.gutter, top = 4.dp, bottom = listEnd()),
        horizontalArrangement = Arrangement.spacedBy(shape.spacing(dims)),
        verticalArrangement = Arrangement.spacedBy(shape.rowSpacing(dims)),
    ) {
        if (state.global && found == null) searchAll("Search $service for “$query”", actions)
        val mine = state.channels.orEmpty()
        channels(mine, found?.channels.orEmpty(), state, actions)
        when {
            !state.global -> {
                if (state.library.isNotEmpty()) {
                    section("Videos")
                    tiles(state.library, global = false, shape, actions, restore, restoreFocusKey)
                } else if (mine.isEmpty()) {
                    note("Nothing from your channels matches.")
                    if (state.canSearchGlobal) searchAll("Search all of $service for “$query”", actions)
                } else {
                    note("None of their recent videos match.")
                }
            }
            found == null -> Unit
            found.loading -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(color = Palette.Accent) }
            }
            else -> {
                found.error?.let {
                    note("$service search failed: $it")
                    searchAll("Try again", actions)
                }
                if (found.videos.isNotEmpty()) {
                    section("Videos")
                    tiles(found.videos, global = true, shape, actions, restore, restoreFocusKey)
                    item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        val done = found.next == null
                        LoadMore(
                            label = when {
                                found.loadingMore -> "Loading more…"
                                done -> "That's everything"
                                found.moreError != null -> "Try again"
                                else -> "Load more"
                            },
                            loading = found.loadingMore, done = done, error = found.moreError,
                            icon = Icons.Filled.ExpandMore, onLoad = actions::loadMore,
                        )
                    }
                } else if (found.error == null) {
                    note("No videos found on $service.")
                }
            }
        }
    }
}

/** One scrolling row, so matching channels never push the videos off screen: followed ones first. */
private fun LazyGridScope.channels(mine: List<SubscriptionEntity>, found: List<Channel>, state: SearchState, actions: SearchActions) {
    val known = mine.mapTo(HashSet()) { it.remoteId }
    val others = found.filter { it.remoteId !in known }
    if (mine.isEmpty() && others.isEmpty()) return
    section("Channels")
    item(key = "channels", span = { GridItemSpan(maxLineSpan) }) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(mine.take(MAX_CHANNELS), key = { it.remoteId }) { s ->
                val channel = Channel(state.service, s.remoteId, s.name, "", s.avatarUrl)
                ChannelCard(channel, followed = true, favorite = s.favorite) { actions.openChannel(channel) }
            }
            items(others, key = { it.remoteId }) { c ->
                val followed = c.remoteId in state.followed
                ChannelCard(c, followed, favorite = false) { if (followed) actions.openChannel(c) else actions.subscribe(c) }
            }
        }
    }
}

private fun LazyGridScope.searchAll(label: String, actions: SearchActions) {
    item(key = "search-all", span = { GridItemSpan(maxLineSpan) }) { MenuItem(Icons.Filled.Search, label) { actions.searchAll() } }
}

private fun LazyGridScope.section(title: String) {
    item(key = "section:$title", span = { GridItemSpan(maxLineSpan) }) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.TextDim, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun LazyGridScope.note(text: String) {
    item(key = "note:$text", span = { GridItemSpan(maxLineSpan) }) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
    }
}

/** A video can show in both scopes, so the scope is part of the key. */
private fun tileKey(row: VideoRow, global: Boolean) = (if (global) "global:" else "lib:") + "${row.source}:${row.remoteId}"

private fun LazyGridScope.tiles(
    rows: List<VideoRow>,
    global: Boolean,
    shape: VideoLayout,
    actions: SearchActions,
    restore: FocusRequester,
    restoreKey: String?,
) {
    items(rows, key = { tileKey(it, global) }) { row ->
        if (shape == VideoLayout.LIST) {
            VideoListItem(row, onClick = { actions.play(row, global) }, onMenu = { actions.menu(row, global) })
        } else {
            VideoTile(
                row = row,
                onClick = { actions.play(row, global) },
                onMenu = { actions.menu(row, global) },
                modifier = if (tileKey(row, global) == restoreKey) Modifier.focusRequester(restore) else Modifier,
                onFocusSettled = { actions.prefetch(row) },
                compact = shape == VideoLayout.GRID,
            )
        }
    }
}

/** A followed channel opens; any other is subscribed to with one press, and opens after that. */
@Composable
private fun ChannelCard(c: Channel, followed: Boolean, favorite: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(LocalDims.current.corner)
    Column(
        Modifier
            .width(124.dp)
            .focusLift(interaction, shape)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ChannelAvatar(c.name, c.avatarUrl, 64.dp)
            if (favorite) {
                Icon(
                    Icons.Filled.Star, "Favorite", tint = Palette.Accent,
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp).background(Palette.Surface, CircleShape).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.size(8.dp))
        Text(c.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Tells the real channel from its imitators.
        c.subscriberCount?.let {
            Text("${compact(it)} subscribers", style = MaterialTheme.typography.labelSmall, color = Palette.TextDim, maxLines = 1)
        }
        Text(
            if (followed) "Subscribed" else "Subscribe",
            style = MaterialTheme.typography.labelMedium,
            color = if (followed) Palette.TextDim else Palette.Accent,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

private const val MAX_CHANNELS = 24
