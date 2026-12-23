package com.xblackbytesx.slopstream.data

import android.content.Context
import com.xblackbytesx.slopstream.ui.components.matchesWords
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** One remembered search. */
@Serializable
data class PastSearch(
    val source: String,
    val query: String,
    val at: Long = 0,
)

/**
 * What was searched, per service (decision 32), newest first, so a search can be run again
 * with one press. On this device only: a private file, never synced, never sent anywhere.
 * [SearchHistoryRules] decides what is kept and what is suggested.
 */
@Singleton
class SearchHistory(
    file: File,
    private val clock: () -> Long = System::currentTimeMillis,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject constructor(@ApplicationContext context: Context) : this(File(context.filesDir, "search-history.json"))

    private val json = Json { ignoreUnknownKeys = true }
    private val saved = SavedList(
        file, scope,
        decode = { json.decodeFromString<List<PastSearch>>(it) },
        encode = { json.encodeToString(it) },
        merge = SearchHistoryRules::merge,
    )

    /** Every service's, newest first. */
    val all: StateFlow<List<PastSearch>> = saved.items

    fun record(source: String, query: String) {
        val at = clock()
        saved.update { SearchHistoryRules.record(it, source, query, at) }
    }

    fun remove(source: String, query: String) = saved.update { SearchHistoryRules.remove(it, source, query) }

    fun clear(source: String) = saved.update { list -> list.filterNot { it.source == source } }
}

/** The rules of [SearchHistory], pure so they are tested. */
object SearchHistoryRules {
    /** Per service. */
    const val KEEP = 30

    /** Shown while typing: few enough to read at a glance and reach with a remote. */
    const val SUGGEST = 6

    private const val MIN_LENGTH = 2
    private val SPACES = Regex("\\s+")

    private fun tidy(query: String) = query.trim().replace(SPACES, " ")

    /** The same search, ignoring case and spacing. */
    fun key(query: String) = tidy(query).lowercase()

    /** [query] moves to the front of its service's list, a repeat replaced rather than added. */
    fun record(list: List<PastSearch>, source: String, query: String, at: Long): List<PastSearch> {
        val q = tidy(query)
        if (q.length < MIN_LENGTH) return list
        val old = list.firstOrNull { it.source == source && key(it.query) == key(q) }
        val entry = PastSearch(source, q, at)
        val rest = list.filterNot { it === old }
        val mine = rest.filter { it.source == source }.take(KEEP - 1)
        return listOf(entry) + mine + rest.filter { it.source != source }
    }

    fun remove(list: List<PastSearch>, source: String, query: String) =
        list.filterNot { it.source == source && key(it.query) == key(query) }

    /** [newer] first; an older copy of the same search goes. */
    fun merge(newer: List<PastSearch>, older: List<PastSearch>): List<PastSearch> {
        val seen = HashSet<Pair<String, String>>()
        return (newer + older).filter { seen.add(it.source to key(it.query)) }
    }

    /**
     * What to offer under the search field for [query] in [source]. Empty field: the recent ones.
     * Typing: those that contain every typed word (as library search matches), the one typed
     * exactly too, so the list a press just ran stays put under the remote's focus.
     */
    fun suggestions(list: List<PastSearch>, source: String, query: String): List<PastSearch> {
        val mine = list.filter { it.source == source }
        val q = query.trim()
        if (q.isEmpty()) return mine
        if (mine.any { key(it.query) == key(q) }) return mine
        return mine.filter { matchesWords(it.query, q) }.take(SUGGEST)
    }
}
