package com.xblackbytesx.slopstream.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PagesState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    /** The last page is in. */
    val done: Boolean = false,
    val error: String? = null,
)

/**
 * A list a service hands out page by page, kept in memory for the life of [scope] and loaded
 * only when asked ([more]): a channel's playlists, the videos of one. [C] is the source's
 * cursor. Pages repeat items now and then, and grids key by [id], so each item shows once.
 */
class Pages<T, C : Any>(
    private val scope: CoroutineScope,
    private val id: (T) -> Any,
    private val load: suspend (C?) -> Pair<List<T>, C?>,
) {
    private val _state = MutableStateFlow(PagesState<T>())
    val state: StateFlow<PagesState<T>> = _state.asStateFlow()
    private var next: C? = null

    /** The first page, unless it was asked for already. */
    fun start() {
        if (_state.value == PagesState<T>()) more()
    }

    /** The next page, or the failed one again; nothing while one loads or after the last. Main thread. */
    fun more() {
        val s = _state.value
        if (s.loading || s.done) return
        _state.update { it.copy(loading = true, error = null) }
        scope.launch {
            attempt { load(next) }
                .onSuccess { (items, cursor) ->
                    next = cursor
                    _state.update { p -> p.copy(items = (p.items + items).distinctBy(id), loading = false, done = cursor == null) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Could not load this") } }
        }
    }

    /** The items again with something about them changed (marks), by [id]: a page may land meanwhile. */
    suspend fun refresh(change: suspend (List<T>) -> List<T>) {
        val changed = change(_state.value.items).associateBy(id)
        _state.update { p -> p.copy(items = p.items.map { changed[id(it)] ?: it }) }
    }
}
