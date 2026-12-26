package com.xblackbytesx.slopstream.ui.nav

import kotlinx.serialization.Serializable

@Serializable data object SearchRoute
@Serializable data object VideosRoute
@Serializable data object ShortsRoute
@Serializable data object WatchLaterRoute
@Serializable data object SubscriptionsRoute
@Serializable data object SettingsRoute
@Serializable data object ImportRoute
@Serializable data object SyncConnectRoute
@Serializable data object PlaylistsRoute
@Serializable data object HistoryRoute
@Serializable data object DownloadsRoute
@Serializable data object ExtractorLogRoute
@Serializable data object PlaybackLogRoute

/** [query] prefills the search, e.g. a channel link shared from a browser. */
@Serializable data class AddChannelRoute(val query: String = "")
@Serializable data class DeviceCheckRoute(val firstRun: Boolean)

/** Signing in to a service that needs an account; [source] is a SourceKey id (Floatplane). */
@Serializable data class SignInRoute(val source: String)
@Serializable data class ChannelRoute(val source: String, val channelId: String, val name: String)
/** One of the user's playlists (decision 39); [id] can be Favorite videos' (FAVORITES). */
@Serializable data class OwnPlaylistRoute(val source: String, val id: String, val title: String)

/** A playlist a channel made, on the service. */
@Serializable data class ChannelPlaylistRoute(val source: String, val playlistId: String, val title: String, val channelName: String)

/**
 * [remote]: a session sent to this TV from another device (decision 28), starting at [startMs];
 * [guest] when it came from someone else, whose library keeps its progress.
 */
@Serializable data class PlayerRoute(
    val source: String,
    val videoId: String,
    val title: String = "",
    val channelName: String = "",
    val remote: String? = null,
    val startMs: Long = -1,
    val guest: Boolean = false,
)

/** The remote for what [target] (a TV) plays. */
@Serializable data class RemoteRoute(val target: String, val name: String)

/** A video's comments (decision 20); [title] names it in the header. */
@Serializable data class CommentsRoute(val source: String, val videoId: String, val title: String = "")

/**
 * The Shorts player pages through the Shorts feed starting at [videoId], or through one
 * channel's Shorts when opened from that channel's page ([channelId]).
 */
@Serializable data class ShortsPlayerRoute(val source: String, val videoId: String, val channelId: String? = null)
