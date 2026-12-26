package com.xblackbytesx.slopstream.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.db.FAVORITES
import com.xblackbytesx.slopstream.data.db.PlaylistDao
import com.xblackbytesx.slopstream.data.db.PlaylistEntity
import com.xblackbytesx.slopstream.data.db.PlaylistItemEntity
import com.xblackbytesx.slopstream.data.db.PlaylistSummary
import com.xblackbytesx.slopstream.data.db.VideoRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The user's own playlists (decision 39): Favorite videos, always there, and the ones they
 * made. Each belongs to one service, like everything else in the library, and syncs. A
 * channel's playlists are the service's and never stored ([ChannelPlaylists]).
 */
@Singleton
class PlaylistRepository @Inject constructor(
    private val dao: PlaylistDao,
    private val settings: Settings,
    private val clock: Clock,
) {
    /** Favorite videos first, then the rest by name. */
    fun observe(source: SourceKey): Flow<List<PlaylistSummary>> = dao.observe(source.id)

    /** Added last, first. */
    fun videos(source: String, playlistId: String): Flow<PagingData<VideoRow>> =
        Pager(PagingConfig(pageSize = 48, enablePlaceholders = false)) { dao.page(source, playlistId) }.flow

    /** The playlist's name; null once it is deleted, here or on another device. */
    fun title(source: String, playlistId: String): Flow<String?> =
        dao.observePlaylist(source, playlistId).map { p -> p?.takeIf { it.deletedAt == null }?.title }.distinctUntilChanged()

    /** Ids of the playlists the video is in. */
    fun containing(source: String, remoteId: String): Flow<Set<String>> =
        dao.observeContaining(source, remoteId).map { it.toSet() }.distinctUntilChanged()

    /** Puts the video in the playlist or takes it out (a tombstone); nothing when it is so already. */
    suspend fun setIn(row: VideoRow, playlistId: String, on: Boolean) {
        val old = dao.item(row.source, playlistId, row.remoteId)
        if ((old != null && old.deletedAt == null) == on) return
        val now = clock.now()
        if (!on) {
            dao.upsertItem(old!!.copy(updatedAt = now, deletedAt = now, deviceId = settings.deviceId()))
            return
        }
        dao.upsertItem(
            PlaylistItemEntity(
                source = row.source,
                playlistId = playlistId,
                remoteId = row.remoteId,
                title = row.title,
                channelId = row.channelId,
                channelName = row.channelName,
                thumbnailUrl = row.thumbnailUrl,
                durationSec = row.durationSec,
                // 0: the service gave no date, and what the row carries only keeps a list in order.
                publishedAt = if (row.dateUnknown) 0 else row.publishedAt,
                kind = row.kind,
                addedAt = now,
                updatedAt = now,
                deletedAt = null,
                deviceId = settings.deviceId(),
            ),
        )
    }

    suspend fun toggleFavorite(row: VideoRow) {
        val old = dao.item(row.source, FAVORITES, row.remoteId)
        setIn(row, FAVORITES, on = old == null || old.deletedAt != null)
    }

    /** Returns the new playlist's id; null for a blank name. */
    suspend fun create(source: String, title: String): String? {
        val name = clean(title) ?: return null
        val now = clock.now()
        val id = UUID.randomUUID().toString()
        dao.upsertPlaylist(PlaylistEntity(source, id, name, addedAt = now, updatedAt = now, deletedAt = null, deviceId = settings.deviceId()))
        return id
    }

    suspend fun rename(source: String, id: String, title: String) = change(source, id) { p, _ ->
        clean(title)?.takeIf { it != p.title }?.let { p.copy(title = it) }
    }

    suspend fun delete(source: String, id: String) = change(source, id) { p, now -> p.copy(deletedAt = now) }

    private suspend fun change(source: String, id: String, f: (PlaylistEntity, Long) -> PlaylistEntity?) {
        val old = dao.playlist(source, id)?.takeIf { it.deletedAt == null } ?: return
        val now = clock.now()
        val new = f(old, now) ?: return
        dao.upsertPlaylist(new.copy(updatedAt = now, deviceId = settings.deviceId()))
    }

    companion object {
        /** As the website limits it. */
        const val MAX_TITLE = 100

        private fun clean(title: String): String? = title.trim().take(MAX_TITLE).takeIf { it.isNotEmpty() }
    }
}
