package com.xblackbytesx.slopstream.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.db.FAVORITES
import com.xblackbytesx.slopstream.data.db.PlaylistDao
import com.xblackbytesx.slopstream.data.db.VideoMeta
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.data.db.WatchDao
import com.xblackbytesx.slopstream.data.db.WatchLaterEntity
import com.xblackbytesx.slopstream.data.db.WatchStateEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchRepository @Inject constructor(
    private val dao: WatchDao,
    private val playlists: PlaylistDao,
    private val settings: Settings,
    private val clock: Clock,
) {
    /**
     * Videos shown from outside the library (search, a channel's playlist), so that one played
     * from there can be saved and named in history. In memory, the last [MAX_OUTSIDE].
     */
    private val outside = object : LinkedHashMap<String, VideoRow>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VideoRow>) = size > MAX_OUTSIDE
    }

    private fun outside(source: String, remoteId: String): VideoRow? = synchronized(outside) { outside["$source:$remoteId"] }

    /**
     * A video that is not in the feed cache, as far as this device knows it: shown from outside
     * the library a moment ago, in Watch later, or in a playlist. Null for any other.
     */
    suspend fun rowOutsideFeed(source: String, remoteId: String): VideoRow? {
        val row = outside(source, remoteId)
            ?: dao.watchLater(source, remoteId)?.takeIf { it.deletedAt == null }?.let {
                savedRow(source, remoteId, it.channelId, it.channelName, it.title, it.publishedAt, it.kind, it.thumbnailUrl, it.durationSec)
            }
            ?: playlists.anyItem(source, remoteId)?.let {
                savedRow(source, remoteId, it.channelId, it.channelName, it.title, it.publishedAt, it.kind, it.thumbnailUrl, it.durationSec)
            }
            ?: return null
        return annotate(listOf(row)).single()
    }

    private fun savedRow(
        source: String, remoteId: String, channelId: String, channelName: String, title: String,
        publishedAt: Long, kind: String, thumbnailUrl: String?, durationSec: Long?,
    ) = VideoRow(
        source = source, remoteId = remoteId, channelId = channelId, channelName = channelName, title = title,
        publishedAt = publishedAt, kind = kind, thumbnailUrl = thumbnailUrl, durationSec = durationSec,
        dateApproximate = false, dateUnknown = publishedAt <= 0,
        positionMs = null, watchDurationMs = null, watched = null, inWatchLater = false,
    )

    fun watchLater(source: SourceKey): Flow<PagingData<VideoRow>> =
        Pager(PagingConfig(pageSize = 48, enablePlaceholders = false)) { dao.pageWatchLater(source.id) }.flow

    /** Watched on this service (here or on a synced device), last watched first. */
    fun history(source: SourceKey): Flow<PagingData<VideoRow>> =
        Pager(PagingConfig(pageSize = 48, enablePlaceholders = false)) { dao.pageHistory(source.id) }.flow

    /** The watch state, unless it was removed from history. */
    suspend fun state(source: String, remoteId: String): WatchStateEntity? =
        dao.state(source, remoteId)?.takeIf { it.deletedAt == null }

    /** Where to start: the saved position, unless the video was finished or barely started. */
    suspend fun resumePositionMs(source: String, remoteId: String): Long {
        val s = state(source, remoteId) ?: return 0
        return if (s.watched || s.positionMs < MIN_RESUME_MS) 0 else s.positionMs
    }

    suspend fun savePosition(source: String, remoteId: String, positionMs: Long, durationMs: Long, ended: Boolean = false) {
        if (durationMs <= 0) return
        val old = state(source, remoteId)
        val watched = ended || isWatched(positionMs, durationMs) || (old?.watched == true)
        dao.upsertState(
            withMeta(
                WatchStateEntity(
                    source = source,
                    remoteId = remoteId,
                    positionMs = if (ended) durationMs else positionMs,
                    durationMs = durationMs,
                    watched = watched,
                    updatedAt = clock.now(),
                    deviceId = settings.deviceId(),
                ),
                old,
            ),
        )
    }

    suspend fun setWatched(source: String, remoteId: String, watched: Boolean) {
        val old = state(source, remoteId)
        dao.upsertState(
            withMeta(
                WatchStateEntity(
                    source = source,
                    remoteId = remoteId,
                    positionMs = if (watched) old?.durationMs ?: 0 else 0,
                    durationMs = old?.durationMs ?: 0,
                    watched = watched,
                    updatedAt = clock.now(),
                    deviceId = settings.deviceId(),
                ),
                old,
            ),
        )
    }

    /** History shows the title and channel: from the feed cache or Watch later, else as before. */
    private suspend fun withMeta(row: WatchStateEntity, old: WatchStateEntity?): WatchStateEntity {
        val m = dao.meta(row.source, row.remoteId)
            ?: outside(row.source, row.remoteId)?.let { VideoMeta(it.title, it.channelId, it.channelName, it.thumbnailUrl, it.kind) }
        return row.copy(
            title = m?.title ?: old?.title,
            channelId = m?.channelId ?: old?.channelId,
            channelName = m?.channelName ?: old?.channelName,
            thumbnailUrl = m?.thumbnailUrl ?: old?.thumbnailUrl,
            kind = m?.kind ?: old?.kind,
        )
    }

    /** Rows from outside the library (YouTube search, a channel's playlist) with this device's watch state added. */
    suspend fun annotate(rows: List<VideoRow>): List<VideoRow> = rows.map { r ->
        val s = state(r.source, r.remoteId)
        val later = dao.watchLater(r.source, r.remoteId)
        r.copy(
            positionMs = s?.positionMs,
            watchDurationMs = s?.durationMs,
            watched = s?.watched,
            inWatchLater = later != null && later.deletedAt == null,
            favorite = playlists.item(r.source, FAVORITES, r.remoteId).let { it != null && it.deletedAt == null },
        )
    }.also { all -> synchronized(outside) { all.forEach { outside["${it.source}:${it.remoteId}"] = it } } }

    /** Adds the row to Watch later, or removes it (tombstone) when it is already there. */
    suspend fun toggleWatchLater(row: VideoRow): Boolean {
        val old = dao.watchLater(row.source, row.remoteId)
        val now = clock.now()
        val add = old == null || old.deletedAt != null
        dao.upsertWatchLater(
            WatchLaterEntity(
                source = row.source,
                remoteId = row.remoteId,
                title = row.title,
                channelId = row.channelId,
                channelName = row.channelName,
                thumbnailUrl = row.thumbnailUrl,
                durationSec = row.durationSec,
                publishedAt = row.publishedAt,
                kind = row.kind,
                addedAt = if (add) now else old.addedAt,
                updatedAt = now,
                deletedAt = if (add) null else now,
                deviceId = settings.deviceId(),
            ),
        )
        return add
    }

    companion object {
        const val MIN_RESUME_MS = 10_000L
        private const val MAX_OUTSIDE = 500

        /** Watched at 90 %, or with under 30 s left of a video over 5 minutes (end screens). */
        fun isWatched(positionMs: Long, durationMs: Long): Boolean =
            durationMs > 0 && (
                positionMs >= durationMs * 0.9 ||
                    (durationMs > 5 * 60_000L && durationMs - positionMs <= 30_000L)
                )
    }
}
