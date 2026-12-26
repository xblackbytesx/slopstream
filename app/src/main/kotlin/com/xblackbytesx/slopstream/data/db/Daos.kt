package com.xblackbytesx.slopstream.data.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

/** Whether the row aliased f, l or w is in Favorite videos: VideoRow.favorite. */
internal const val F_FAVORITE =
    "EXISTS (SELECT 1 FROM playlist_item v WHERE v.source = f.source AND v.playlistId = '$FAVORITES' AND v.remoteId = f.remoteId AND v.deletedAt IS NULL) AS favorite"
internal const val L_FAVORITE =
    "EXISTS (SELECT 1 FROM playlist_item v WHERE v.source = l.source AND v.playlistId = '$FAVORITES' AND v.remoteId = l.remoteId AND v.deletedAt IS NULL) AS favorite"
internal const val W_FAVORITE =
    "EXISTS (SELECT 1 FROM playlist_item v WHERE v.source = w.source AND v.playlistId = '$FAVORITES' AND v.remoteId = w.remoteId AND v.deletedAt IS NULL) AS favorite"

internal const val VIDEO_ROW_COLUMNS = """
    f.source, f.remoteId, f.channelId, f.channelName, f.title, f.publishedAt, f.kind,
    f.thumbnailUrl, f.durationSec, f.dateApproximate, f.dateUnknown,
    w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
    (l.remoteId IS NOT NULL AND l.deletedAt IS NULL) AS inWatchLater, $F_FAVORITE
"""

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscription WHERE source = :source AND deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeActive(source: String): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscription WHERE deletedAt IS NULL")
    suspend fun active(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscription WHERE source = :source AND deletedAt IS NULL")
    suspend fun activeIn(source: String): List<SubscriptionEntity>

    @Query("SELECT * FROM subscription WHERE source = :source AND remoteId = :remoteId")
    suspend fun get(source: String, remoteId: String): SubscriptionEntity?

    @Query("SELECT COUNT(*) FROM subscription WHERE source = :source AND deletedAt IS NULL")
    fun observeCount(source: String): Flow<Int>

    @Query("SELECT * FROM subscription WHERE source = :source AND remoteId = :remoteId")
    fun observe(source: String, remoteId: String): Flow<SubscriptionEntity?>

    @Upsert
    suspend fun upsertRaw(rows: List<SubscriptionEntity>)

    /** A local change: keeps the sync bookkeeping and marks the rows unsynced. */
    @Transaction
    suspend fun upsert(rows: List<SubscriptionEntity>) {
        upsertRaw(
            rows.map { r ->
                val old = get(r.source, r.remoteId)
                r.copy(
                    rev = old?.rev,
                    localVersion = (old?.localVersion ?: 0) + 1,
                    syncedVersion = old?.syncedVersion ?: 0,
                    feedRev = old?.feedRev ?: 0,
                )
            },
        )
    }

    @Query("UPDATE subscription SET lastRefreshAt = :at, lastError = :error WHERE source = :source AND remoteId = :remoteId")
    suspend fun markRefreshed(source: String, remoteId: String, at: Long, error: String?)

    @Query("UPDATE subscription SET name = :name WHERE source = :source AND remoteId = :remoteId AND name != :name")
    suspend fun rename(source: String, remoteId: String, name: String)

    @Query("UPDATE subscription SET feedRev = :rev WHERE source = :source AND remoteId = :remoteId")
    suspend fun setFeedRev(source: String, remoteId: String, rev: Long)
}

@Dao
interface FeedDao {
    /**
     * Subscribed channels only: unsubscribing hides a channel's items without deleting them.
     * Older videos loaded on a channel page stay on that page.
     */
    @Query(
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        JOIN subscription s ON s.source = f.source AND s.remoteId = f.channelId AND s.deletedAt IS NULL
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE f.source = :source AND f.kind IN (:kinds) AND f.archived = 0
        ORDER BY f.publishedAt DESC, f.remoteId
        """,
    )
    fun page(source: String, kinds: List<String>): PagingSource<Int, VideoRow>

    @Query(
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE f.source = :source AND f.channelId = :channelId AND f.kind IN (:kinds)
        ORDER BY f.publishedAt DESC, f.remoteId
        """,
    )
    fun pageChannel(source: String, channelId: String, kinds: List<String>): PagingSource<Int, VideoRow>

    /** The Shorts player pages through this list in order. */
    @Query(
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        JOIN subscription s ON s.source = f.source AND s.remoteId = f.channelId AND s.deletedAt IS NULL
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE f.source = :source AND f.kind = 'SHORT' AND f.archived = 0
        ORDER BY f.publishedAt DESC, f.remoteId
        LIMIT :limit
        """,
    )
    suspend fun shorts(source: String, limit: Int): List<VideoRow>

    /** One channel's Shorts in the order of its channel page ([pageChannel]), older loads included. */
    @Query(
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE f.source = :source AND f.channelId = :channelId AND f.kind = 'SHORT'
        ORDER BY f.publishedAt DESC, f.remoteId
        """,
    )
    suspend fun channelShorts(source: String, channelId: String): List<VideoRow>

    @Query(
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE f.source = :source AND f.remoteId = :remoteId
        """,
    )
    suspend fun row(source: String, remoteId: String): VideoRow?

    @Query("SELECT * FROM feed_item WHERE source = :source AND remoteId = :remoteId")
    suspend fun get(source: String, remoteId: String): FeedItemEntity?

    /** Library search, built by [LibrarySearch]: feed items of followed channels, Watch later. */
    @RawQuery
    suspend fun search(query: SupportSQLiteQuery): List<VideoRow>

    @Query("SELECT remoteId FROM feed_item WHERE source = :source AND channelId = :channelId")
    suspend fun idsForChannel(source: String, channelId: String): List<String>

    /** The oldest cached date of one channel and kind; undated older items are placed below it. */
    @Query("SELECT MIN(publishedAt) FROM feed_item WHERE source = :source AND channelId = :channelId AND kind = :kind")
    suspend fun oldest(source: String, channelId: String, kind: String): Long?

    @Upsert
    suspend fun upsert(rows: List<FeedItemEntity>)

    /** Older videos from a channel page; rows already cached stay as they are. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addArchived(rows: List<FeedItemEntity>)

    /** An item the server says is gone (an ended livestream). */
    @Query("DELETE FROM feed_item WHERE source = :source AND remoteId = :remoteId")
    suspend fun delete(source: String, remoteId: String)

    @Query("UPDATE feed_item SET durationSec = :durationSec WHERE source = :source AND remoteId = :remoteId")
    suspend fun setDuration(source: String, remoteId: String, durationSec: Long)

    /**
     * Keeps the newest [keep] items per channel and kind. RSS only ever returns the latest 15,
     * so older items exist only here; the cap keeps the cache bounded without losing history
     * anyone scrolls to. Archived items are the user's own loading and are never pruned.
     */
    @Query(
        """
        DELETE FROM feed_item WHERE source = :source AND channelId = :channelId AND kind = :kind AND archived = 0 AND remoteId NOT IN (
            SELECT remoteId FROM feed_item WHERE source = :source AND channelId = :channelId AND kind = :kind AND archived = 0
            ORDER BY publishedAt DESC LIMIT :keep
        )
        """,
    )
    suspend fun prune(source: String, channelId: String, kind: String, keep: Int)

    @Query("DELETE FROM feed_item WHERE source = :source AND channelId = :channelId AND kind = :kind AND archived = 0 AND remoteId NOT IN (:keep)")
    suspend fun deleteMissing(source: String, channelId: String, kind: String, keep: List<String>)

    /**
     * Merges one channel's fresh items. Existing rows keep a known duration when the new
     * fetch has none (RSS never carries durations), and the better known date: the channel tabs
     * (used when RSS fails) say "3 days ago" or nothing, which must not replace an exact date or
     * send a dateless Short to the top again. For [completeKinds] the fresh list is the
     * whole truth, so cached items of those kinds that it lacks are dropped (an ended stream).
     */
    @Transaction
    suspend fun merge(source: String, channelId: String, fresh: List<FeedItemEntity>, keepPerKind: Int, completeKinds: Set<String> = emptySet()) {
        val merged = fresh.map { new ->
            val old = get(new.source, new.remoteId)
            when {
                old == null -> new
                // A refresh that meets an archived item leaves it archived (never pruned).
                else -> new.copy(durationSec = new.durationSec ?: old.durationSec, archived = old.archived || new.archived).withDateOf(old)
            }
        }
        upsert(merged)
        completeKinds.forEach { kind -> deleteMissing(source, channelId, kind, fresh.filter { it.kind == kind }.map { it.remoteId }) }
        fresh.map { it.kind }.distinct().forEach { prune(source, channelId, it, keepPerKind) }
    }
}

/** [old]'s date unless this one is exact, or at least better known (a guess after no date). */
private fun FeedItemEntity.withDateOf(old: FeedItemEntity): FeedItemEntity {
    fun FeedItemEntity.known() = if (dateUnknown) 0 else if (dateApproximate) 1 else 2
    if (known() == 2 || known() > old.known()) return this
    return copy(publishedAt = old.publishedAt, dateApproximate = old.dateApproximate, dateUnknown = old.dateUnknown)
}

@Dao
interface WatchDao {
    @Query("SELECT * FROM watch_state WHERE source = :source AND remoteId = :remoteId")
    suspend fun state(source: String, remoteId: String): WatchStateEntity?

    @Upsert
    suspend fun upsertStateRaw(row: WatchStateEntity)

    /** A local change: keeps the sync bookkeeping and marks the row unsynced. */
    @Transaction
    suspend fun upsertState(row: WatchStateEntity) {
        val old = state(row.source, row.remoteId)
        upsertStateRaw(row.copy(rev = old?.rev, localVersion = (old?.localVersion ?: 0) + 1, syncedVersion = old?.syncedVersion ?: 0))
    }

    /** What a history entry shows, from the feed cache, Watch later or a playlist. */
    @Query(
        """
        SELECT title, channelId, channelName, thumbnailUrl, kind FROM feed_item WHERE source = :source AND remoteId = :remoteId
        UNION ALL
        SELECT title, channelId, channelName, thumbnailUrl, kind FROM watch_later WHERE source = :source AND remoteId = :remoteId
        UNION ALL
        SELECT title, channelId, channelName, thumbnailUrl, kind FROM playlist_item WHERE source = :source AND remoteId = :remoteId
        LIMIT 1
        """,
    )
    suspend fun meta(source: String, remoteId: String): VideoMeta?

    @Query(
        """
        SELECT l.source, l.remoteId, l.channelId, l.channelName, l.title, l.publishedAt, l.kind,
            l.thumbnailUrl, l.durationSec, 0 AS dateApproximate,
            COALESCE((SELECT x.dateUnknown FROM feed_item x WHERE x.source = l.source AND x.remoteId = l.remoteId), 0) AS dateUnknown,
            w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
            1 AS inWatchLater, $L_FAVORITE
        FROM watch_later l
        LEFT JOIN watch_state w ON w.source = l.source AND w.remoteId = l.remoteId AND w.deletedAt IS NULL
        WHERE l.source = :source AND l.deletedAt IS NULL
        ORDER BY l.addedAt DESC
        """,
    )
    fun pageWatchLater(source: String): PagingSource<Int, VideoRow>

    /** What was watched on this service, last watched first; display fields from the history row. */
    @Query(
        """
        SELECT w.source, w.remoteId,
            COALESCE(w.channelId, f.channelId, '') AS channelId, COALESCE(w.channelName, f.channelName, '') AS channelName,
            COALESCE(w.title, f.title, w.remoteId) AS title, COALESCE(f.publishedAt, w.updatedAt) AS publishedAt,
            COALESCE(w.kind, f.kind, 'VIDEO') AS kind, COALESCE(w.thumbnailUrl, f.thumbnailUrl) AS thumbnailUrl,
            COALESCE(f.durationSec, w.durationMs / 1000) AS durationSec, 0 AS dateApproximate, COALESCE(f.dateUnknown, 0) AS dateUnknown,
            w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
            (l.remoteId IS NOT NULL AND l.deletedAt IS NULL) AS inWatchLater, $W_FAVORITE
        FROM watch_state w
        LEFT JOIN feed_item f ON f.source = w.source AND f.remoteId = w.remoteId
        LEFT JOIN watch_later l ON l.source = w.source AND l.remoteId = w.remoteId
        WHERE w.source = :source AND w.deletedAt IS NULL
        ORDER BY w.updatedAt DESC
        """,
    )
    fun pageHistory(source: String): PagingSource<Int, VideoRow>

    @Query("SELECT * FROM watch_later WHERE source = :source AND remoteId = :remoteId")
    suspend fun watchLater(source: String, remoteId: String): WatchLaterEntity?

    @Upsert
    suspend fun upsertWatchLaterRaw(row: WatchLaterEntity)

    /** A local change: keeps the sync bookkeeping and marks the row unsynced. */
    @Transaction
    suspend fun upsertWatchLater(row: WatchLaterEntity) {
        val old = watchLater(row.source, row.remoteId)
        upsertWatchLaterRaw(row.copy(rev = old?.rev, localVersion = (old?.localVersion ?: 0) + 1, syncedVersion = old?.syncedVersion ?: 0))
    }
}

/** The user's own playlists (decision 39). */
@Dao
interface PlaylistDao {
    /** Favorite videos first, then the user's own by name. */
    @Query(
        """
        SELECT p.id, p.title,
            (SELECT COUNT(*) FROM playlist_item i WHERE i.source = :source AND i.playlistId = p.id AND i.deletedAt IS NULL) AS videos,
            (SELECT i.remoteId FROM playlist_item i WHERE i.source = :source AND i.playlistId = p.id AND i.deletedAt IS NULL
                ORDER BY i.addedAt DESC, i.remoteId LIMIT 1) AS coverId,
            (SELECT i.thumbnailUrl FROM playlist_item i WHERE i.source = :source AND i.playlistId = p.id AND i.deletedAt IS NULL
                ORDER BY i.addedAt DESC, i.remoteId LIMIT 1) AS coverUrl
        FROM (
            SELECT '$FAVORITES' AS id, '' AS title
            UNION ALL
            SELECT remoteId AS id, title FROM playlist WHERE source = :source AND deletedAt IS NULL
        ) p
        ORDER BY p.id != '$FAVORITES', p.title COLLATE NOCASE, p.id
        """,
    )
    fun observe(source: String): Flow<List<PlaylistSummary>>

    @Query(
        """
        SELECT l.source, l.remoteId, l.channelId, l.channelName, l.title, l.publishedAt, l.kind,
            l.thumbnailUrl, l.durationSec, 0 AS dateApproximate, (l.publishedAt <= 0) AS dateUnknown,
            w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
            (n.remoteId IS NOT NULL AND n.deletedAt IS NULL) AS inWatchLater, $L_FAVORITE
        FROM playlist_item l
        LEFT JOIN watch_state w ON w.source = l.source AND w.remoteId = l.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later n ON n.source = l.source AND n.remoteId = l.remoteId
        WHERE l.source = :source AND l.playlistId = :playlistId AND l.deletedAt IS NULL
        ORDER BY l.addedAt DESC, l.remoteId
        """,
    )
    fun page(source: String, playlistId: String): PagingSource<Int, VideoRow>

    /** The playlists [remoteId] is in, deleted playlists included. */
    @Query("SELECT playlistId FROM playlist_item WHERE source = :source AND remoteId = :remoteId AND deletedAt IS NULL")
    fun observeContaining(source: String, remoteId: String): Flow<List<String>>

    @Query("SELECT * FROM playlist WHERE source = :source AND remoteId = :id")
    fun observePlaylist(source: String, id: String): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlist WHERE source = :source AND remoteId = :id")
    suspend fun playlist(source: String, id: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_item WHERE source = :source AND playlistId = :playlistId AND remoteId = :remoteId")
    suspend fun item(source: String, playlistId: String, remoteId: String): PlaylistItemEntity?

    /** Any saved copy of a video, for one that is not in the feed cache. */
    @Query("SELECT * FROM playlist_item WHERE source = :source AND remoteId = :remoteId AND deletedAt IS NULL LIMIT 1")
    suspend fun anyItem(source: String, remoteId: String): PlaylistItemEntity?

    @Upsert
    suspend fun upsertPlaylistRaw(row: PlaylistEntity)

    @Upsert
    suspend fun upsertItemRaw(row: PlaylistItemEntity)

    /** A local change: keeps the sync bookkeeping and marks the row unsynced. */
    @Transaction
    suspend fun upsertPlaylist(row: PlaylistEntity) {
        val old = playlist(row.source, row.remoteId)
        upsertPlaylistRaw(row.copy(rev = old?.rev, localVersion = (old?.localVersion ?: 0) + 1, syncedVersion = old?.syncedVersion ?: 0))
    }

    /** A local change: keeps the sync bookkeeping and marks the row unsynced. */
    @Transaction
    suspend fun upsertItem(row: PlaylistItemEntity) {
        val old = item(row.source, row.playlistId, row.remoteId)
        upsertItemRaw(row.copy(rev = old?.rev, localVersion = (old?.localVersion ?: 0) + 1, syncedVersion = old?.syncedVersion ?: 0))
    }
}

/** A video's display fields, for its history entry. */
data class VideoMeta(
    val title: String,
    val channelId: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val kind: String,
)

/**
 * The sync engine's view of the synced tables: unsynced rows out, server rows in. A row is
 * unsynced while `localVersion > syncedVersion`; server rows are written with both equal, so
 * applying them never marks anything for sending.
 */
@Dao
interface SyncDao {
    @Query("SELECT * FROM subscription WHERE localVersion > syncedVersion LIMIT :limit")
    suspend fun unsyncedSubscriptions(limit: Int): List<SubscriptionEntity>

    @Query("SELECT * FROM watch_later WHERE localVersion > syncedVersion LIMIT :limit")
    suspend fun unsyncedWatchLater(limit: Int): List<WatchLaterEntity>

    @Query("SELECT * FROM watch_state WHERE localVersion > syncedVersion LIMIT :limit")
    suspend fun unsyncedWatchState(limit: Int): List<WatchStateEntity>

    @Query(
        """
        SELECT (SELECT COUNT(*) FROM subscription WHERE localVersion > syncedVersion)
             + (SELECT COUNT(*) FROM watch_later WHERE localVersion > syncedVersion)
             + (SELECT COUNT(*) FROM watch_state WHERE localVersion > syncedVersion)
             + (SELECT COUNT(*) FROM playlist WHERE localVersion > syncedVersion)
             + (SELECT COUNT(*) FROM playlist_item WHERE localVersion > syncedVersion)
        """,
    )
    fun observeUnsynced(): Flow<Int>

    /** The version that was sent is on the server now; a newer local edit stays unsynced. */
    @Query("UPDATE subscription SET syncedVersion = :version WHERE source = :source AND remoteId = :remoteId AND syncedVersion < :version")
    suspend fun sentSubscription(source: String, remoteId: String, version: Long)

    @Query("UPDATE watch_later SET syncedVersion = :version WHERE source = :source AND remoteId = :remoteId AND syncedVersion < :version")
    suspend fun sentWatchLater(source: String, remoteId: String, version: Long)

    @Query("UPDATE watch_state SET syncedVersion = :version WHERE source = :source AND remoteId = :remoteId AND syncedVersion < :version")
    suspend fun sentWatchState(source: String, remoteId: String, version: Long)

    /** The server has what this device sent; a newer local edit builds on that rev. */
    @Query("UPDATE subscription SET rev = :rev WHERE source = :source AND remoteId = :remoteId")
    suspend fun rebaseSubscription(source: String, remoteId: String, rev: Long?)

    @Query("UPDATE watch_later SET rev = :rev WHERE source = :source AND remoteId = :remoteId")
    suspend fun rebaseWatchLater(source: String, remoteId: String, rev: Long?)

    @Query("UPDATE watch_state SET rev = :rev WHERE source = :source AND remoteId = :remoteId")
    suspend fun rebaseWatchState(source: String, remoteId: String, rev: Long?)

    @Query("SELECT * FROM subscription WHERE source = :source AND remoteId = :remoteId")
    suspend fun subscription(source: String, remoteId: String): SubscriptionEntity?

    @Query("SELECT * FROM watch_later WHERE source = :source AND remoteId = :remoteId")
    suspend fun watchLater(source: String, remoteId: String): WatchLaterEntity?

    @Query("SELECT * FROM watch_state WHERE source = :source AND remoteId = :remoteId")
    suspend fun watchState(source: String, remoteId: String): WatchStateEntity?

    @Upsert
    suspend fun putSubscription(row: SubscriptionEntity)

    @Upsert
    suspend fun putWatchLater(row: WatchLaterEntity)

    @Upsert
    suspend fun putWatchState(row: WatchStateEntity)

    /** A new server, or one restored from an older backup: everything goes up again. */
    @Query("UPDATE subscription SET rev = NULL, localVersion = syncedVersion + 1")
    suspend fun resendSubscriptions()

    @Query("UPDATE watch_later SET rev = NULL, localVersion = syncedVersion + 1")
    suspend fun resendWatchLater()

    @Query("UPDATE watch_state SET rev = NULL, localVersion = syncedVersion + 1")
    suspend fun resendWatchState()

    /**
     * "Replace this device's library with the server's": the one hard delete, chosen by the
     * user when connecting; the server's copy comes right after.
     */
    @Query("DELETE FROM subscription")
    suspend fun clearSubscriptions()

    @Query("DELETE FROM watch_later")
    suspend fun clearWatchLater()

    @Query("DELETE FROM watch_state")
    suspend fun clearWatchState()

    // Playlists (decision 39): the same operations.
    @Query("SELECT * FROM playlist WHERE localVersion > syncedVersion LIMIT :limit")
    suspend fun unsyncedPlaylists(limit: Int): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_item WHERE localVersion > syncedVersion LIMIT :limit")
    suspend fun unsyncedPlaylistItems(limit: Int): List<PlaylistItemEntity>

    @Query("UPDATE playlist SET syncedVersion = :version WHERE source = :source AND remoteId = :remoteId AND syncedVersion < :version")
    suspend fun sentPlaylist(source: String, remoteId: String, version: Long)

    @Query("UPDATE playlist_item SET syncedVersion = :version WHERE source = :source AND playlistId = :playlistId AND remoteId = :remoteId AND syncedVersion < :version")
    suspend fun sentPlaylistItem(source: String, playlistId: String, remoteId: String, version: Long)

    @Query("UPDATE playlist SET rev = :rev WHERE source = :source AND remoteId = :remoteId")
    suspend fun rebasePlaylist(source: String, remoteId: String, rev: Long?)

    @Query("UPDATE playlist_item SET rev = :rev WHERE source = :source AND playlistId = :playlistId AND remoteId = :remoteId")
    suspend fun rebasePlaylistItem(source: String, playlistId: String, remoteId: String, rev: Long?)

    @Query("SELECT * FROM playlist WHERE source = :source AND remoteId = :remoteId")
    suspend fun playlist(source: String, remoteId: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_item WHERE source = :source AND playlistId = :playlistId AND remoteId = :remoteId")
    suspend fun playlistItem(source: String, playlistId: String, remoteId: String): PlaylistItemEntity?

    @Upsert
    suspend fun putPlaylist(row: PlaylistEntity)

    @Upsert
    suspend fun putPlaylistItem(row: PlaylistItemEntity)

    @Query("UPDATE playlist SET rev = NULL, localVersion = syncedVersion + 1")
    suspend fun resendPlaylists()

    @Query("UPDATE playlist_item SET rev = NULL, localVersion = syncedVersion + 1")
    suspend fun resendPlaylistItems()

    @Query("DELETE FROM playlist")
    suspend fun clearPlaylists()

    @Query("DELETE FROM playlist_item")
    suspend fun clearPlaylistItems()
}

/**
 * Builds the library search: every word must appear in the title or the channel name. SQLite's
 * LIKE ignores case for ASCII letters only, so "ÉCOLE" does not find "école".
 */
object LibrarySearch {
    const val LIMIT = 120
    private const val MAX_WORDS = 6
    private val SPACES = Regex("\\s+")

    fun words(query: String): List<String> =
        query.trim().split(SPACES).filter { it.isNotEmpty() }.distinct().take(MAX_WORDS)

    private fun like(word: String) = "%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    /** Followed channels' feed items of one service. Null when there is nothing to search for. */
    fun feedQuery(source: String, query: String): SupportSQLiteQuery? = build(source, query) { where ->
        """
        SELECT $VIDEO_ROW_COLUMNS
        FROM feed_item f
        JOIN subscription s ON s.source = f.source AND s.remoteId = f.channelId AND s.deletedAt IS NULL
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later l ON l.source = f.source AND l.remoteId = f.remoteId
        WHERE $where
        ORDER BY f.publishedAt DESC, f.remoteId
        LIMIT $LIMIT
        """
    }

    /** Watch later, including videos of channels no longer followed. */
    fun watchLaterQuery(source: String, query: String): SupportSQLiteQuery? = build(source, query) { where ->
        """
        SELECT f.source, f.remoteId, f.channelId, f.channelName, f.title, f.publishedAt, f.kind,
            f.thumbnailUrl, f.durationSec, 0 AS dateApproximate,
            COALESCE((SELECT x.dateUnknown FROM feed_item x WHERE x.source = f.source AND x.remoteId = f.remoteId), 0) AS dateUnknown,
            w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
            1 AS inWatchLater, $F_FAVORITE
        FROM watch_later f
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        WHERE f.deletedAt IS NULL AND $where
        ORDER BY f.publishedAt DESC, f.remoteId
        LIMIT $LIMIT
        """
    }

    /** The user's playlists, videos of channels not followed included. A video can come back twice. */
    fun playlistQuery(source: String, query: String): SupportSQLiteQuery? = build(source, query) { where ->
        """
        SELECT f.source, f.remoteId, f.channelId, f.channelName, f.title, f.publishedAt, f.kind,
            f.thumbnailUrl, f.durationSec, 0 AS dateApproximate, (f.publishedAt <= 0) AS dateUnknown,
            w.positionMs AS positionMs, w.durationMs AS watchDurationMs, w.watched AS watched,
            (n.remoteId IS NOT NULL AND n.deletedAt IS NULL) AS inWatchLater, $F_FAVORITE
        FROM playlist_item f
        LEFT JOIN watch_state w ON w.source = f.source AND w.remoteId = f.remoteId AND w.deletedAt IS NULL
        LEFT JOIN watch_later n ON n.source = f.source AND n.remoteId = f.remoteId
        WHERE f.deletedAt IS NULL AND $where
            AND (f.playlistId = '$FAVORITES' OR EXISTS (
                SELECT 1 FROM playlist p WHERE p.source = f.source AND p.remoteId = f.playlistId AND p.deletedAt IS NULL))
        ORDER BY f.publishedAt DESC, f.remoteId
        LIMIT $LIMIT
        """
    }

    private fun build(source: String, query: String, sql: (where: String) -> String): SupportSQLiteQuery? {
        val words = words(query).takeIf { it.isNotEmpty() } ?: return null
        val where = "f.source = ? AND " + words.joinToString(" AND ") { "(f.title LIKE ? ESCAPE '\\' OR f.channelName LIKE ? ESCAPE '\\')" }
        val args = listOf(source) + words.flatMap { listOf(like(it), like(it)) }
        return SimpleSQLiteQuery(sql(where), args.toTypedArray())
    }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM download WHERE source = :source AND remoteId = :remoteId")
    suspend fun get(source: String, remoteId: String): DownloadEntity?

    @Query("SELECT * FROM download")
    suspend fun all(): List<DownloadEntity>

    /** The oldest one still to do; a RUNNING row is one a stopped worker left behind. */
    @Query("SELECT * FROM download WHERE state IN ('QUEUED', 'RUNNING') ORDER BY addedAt LIMIT 1")
    suspend fun next(): DownloadEntity?

    @Upsert
    suspend fun upsert(row: DownloadEntity)

    @Query("UPDATE download SET state = :state, error = :error, finishedAt = :finishedAt WHERE source = :source AND remoteId = :remoteId")
    suspend fun setState(source: String, remoteId: String, state: String, error: String? = null, finishedAt: Long? = null)

    @Query("UPDATE download SET doneBytes = :doneBytes, sizeBytes = MAX(sizeBytes, :doneBytes) WHERE source = :source AND remoteId = :remoteId")
    suspend fun progress(source: String, remoteId: String, doneBytes: Long)

    @Query("UPDATE download SET sizeBytes = :sizeBytes WHERE source = :source AND remoteId = :remoteId")
    suspend fun setSize(source: String, remoteId: String, sizeBytes: Long)

    @Query("DELETE FROM download WHERE source = :source AND remoteId = :remoteId")
    suspend fun delete(source: String, remoteId: String)
}
