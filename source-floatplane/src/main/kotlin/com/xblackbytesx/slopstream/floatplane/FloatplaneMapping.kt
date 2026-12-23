package com.xblackbytesx.slopstream.floatplane

import com.xblackbytesx.slopstream.core.Channel
import com.xblackbytesx.slopstream.core.Comment
import com.xblackbytesx.slopstream.core.CommentsPage
import com.xblackbytesx.slopstream.core.HtmlText
import com.xblackbytesx.slopstream.core.VideoItem
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.core.playback.VideoCandidate
import com.xblackbytesx.slopstream.core.playback.VideoDetails
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Floatplane's shapes to ours. Pure, so FloatplaneMappingTest covers it.
 *
 * Identity: a subscription is a **creator** (that is what Floatplane sells), so the creator id is
 * our channel id and one request fetches everything it posts. A post's sub-channel (TechLinked,
 * ShortCircuit, ...) only names the tile. A feed item is a **post**, not a video attachment:
 * posts are what Floatplane lists, dates and tracks progress for.
 */
object FloatplaneMapping {

    fun creatorUrl(urlname: String, site: FloatplaneSite = FloatplaneSite.FLOATPLANE) = "${site.baseUrl}/channel/$urlname/home"

    fun channel(c: CreatorDto, site: FloatplaneSite = FloatplaneSite.FLOATPLANE) = Channel(
        source = site.key,
        remoteId = c.id,
        name = c.title,
        url = creatorUrl(c.urlname, site),
        avatarUrl = c.icon?.pick(200),
    )

    /** The sub-channel id of a post: the list endpoint sends an object or a bare id. */
    fun channelIdOf(post: PostDto): String? = when (val ch = post.channel) {
        is JsonObject -> ch["id"]?.jsonPrimitive?.contentOrNull
        is JsonPrimitive -> ch.contentOrNull
        else -> null
    }

    private fun channelTitleOf(post: PostDto): String? =
        (post.channel as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull

    /**
     * Video posts the account can play, newest first. Posts outside the user's plan and posts
     * without video are left out: this is a video player, and a locked tile is a dead end.
     */
    fun feedItems(
        creator: CreatorDto,
        posts: List<PostDto>,
        channelTitles: Map<String, String>,
        site: FloatplaneSite = FloatplaneSite.FLOATPLANE,
    ): List<VideoItem> =
        posts.filter { it.metadata.hasVideo && it.isAccessible }
            .map { p ->
                VideoItem(
                    source = site.key,
                    remoteId = p.id,
                    channelId = creator.id,
                    channelName = channelTitleOf(p) ?: channelIdOf(p)?.let(channelTitles::get) ?: creator.title,
                    title = p.title,
                    publishedAt = Instant.parse(p.releaseDate),
                    kind = VideoKind.VIDEO,
                    thumbnailUrl = p.thumbnail?.pick(640),
                    durationSec = p.metadata.videoDuration.roundToInt().toLong().takeIf { it > 0 },
                )
            }
            .sortedByDescending { it.publishedAt }

    private const val LIVE_PREFIX = "live:"

    /** The feed id of a creator's livestream: one per creator, replaced when the stream changes. */
    fun liveId(creatorId: String) = LIVE_PREFIX + creatorId

    /** The page of a post on the site; null for a [liveId], which is not a post. */
    fun postUrl(id: String, site: FloatplaneSite): String? = if (creatorOfLiveId(id) != null) null else "${site.baseUrl}/post/$id"

    fun creatorOfLiveId(id: String): String? = id.takeIf { it.startsWith(LIVE_PREFIX) }?.removePrefix(LIVE_PREFIX)

    /** The on-air stream as a tile. Dated [now] so it leads the feed while it lasts. */
    fun liveItem(creator: CreatorDto, stream: LiveStreamDto, now: Instant, site: FloatplaneSite = FloatplaneSite.FLOATPLANE) = VideoItem(
        source = site.key,
        remoteId = liveId(creator.id),
        channelId = creator.id,
        channelName = creator.title,
        title = stream.title.ifBlank { "${creator.title} is live" },
        publishedAt = now,
        kind = VideoKind.LIVE,
        thumbnailUrl = stream.thumbnail?.pick(640),
    )

    /** The post's write-up as plain text; Floatplane counts no views. */
    fun details(post: PostDetailDto) = VideoDetails(HtmlText.plain(post.text))

    /** The video a post plays first: attachment order as the creator arranged it. */
    fun firstPlayable(post: PostDetailDto): VideoAttachmentDto? {
        val byId = post.videoAttachments.associateBy { it.id }
        val ordered = post.attachmentOrder.mapNotNull(byId::get) + post.videoAttachments.filter { it.id !in post.attachmentOrder }
        return ordered.firstOrNull { it.isAccessible && !it.isProcessing }
    }

    /** A playable variant: its stream URL and what the selector needs to rank it. */
    data class Variant(val candidate: VideoCandidate, val url: String, val label: String, val audioBitrate: Long? = null)

    /** The creator of a post (its id and name), from the post's creator object. */
    fun creatorOf(post: PostDetailDto): Pair<String, String>? {
        val c = post.creator as? JsonObject ?: return null
        val id = c["id"]?.jsonPrimitive?.contentOrNull ?: return null
        return id to (c["title"]?.jsonPrimitive?.contentOrNull ?: "")
    }

    fun variants(delivery: DeliveryDto): List<Variant> = delivery.groups.flatMap { group ->
        group.variants
            .filter { it.enabled && !it.hidden && it.url.isNotBlank() }
            .mapNotNull { v ->
                val video = v.meta?.video ?: return@mapNotNull null
                val origin = (v.origins ?: group.origins).firstOrNull()?.url ?: return@mapNotNull null
                Variant(
                    candidate = VideoCandidate(
                        id = v.name,
                        codecs = video.codec.orEmpty(),
                        width = video.width,
                        height = video.height,
                        fps = video.fps.roundToInt(),
                        bitrate = (video.bitrate?.average ?: 0L).toInt(),
                        hdr = video.isHdr,
                    ),
                    url = origin.trimEnd('/') + v.url,
                    label = v.label,
                    audioBitrate = v.meta.audio?.bitrate?.average,
                )
            }
    }

    /**
     * Why a download offer came out empty, with what the service listed, so the message on the
     * device says what to fix (2026-11-09: Sauce+ downloads failed with no clue why).
     */
    fun noDownload(site: String, delivery: DeliveryDto): String {
        val all = delivery.groups.flatMap { it.variants }
        if (all.isEmpty()) return "$site lists no download files for this video"
        val files = all.joinToString("; ") { v ->
            val video = v.meta?.video
            buildList {
                add(v.label.ifBlank { v.name })
                add(video?.let { "${it.codec ?: "no codec"} ${it.width}x${it.height}" } ?: "no picture info")
                if (!v.enabled) add("off")
                if (v.hidden) add("hidden")
                if (v.url.isBlank()) add("no link")
            }.joinToString(" ")
        }
        return "No download this device can play. $site offers: $files"
    }

    /** Every listed download file switched off: the site does not hand out files (Sauce+). */
    fun filesSwitchedOff(delivery: DeliveryDto): Boolean {
        val all = delivery.groups.flatMap { it.variants }
        return all.isNotEmpty() && all.none { it.enabled && it.url.isNotBlank() }
    }

    /** The user id of the post's creator, to mark their comments. */
    fun ownerOf(post: PostDetailDto): String? = when (val owner = (post.creator as? JsonObject)?.get("owner")) {
        is JsonObject -> owner["id"]?.jsonPrimitive?.contentOrNull
        is JsonPrimitive -> owner.contentOrNull
        else -> null
    }

    /** Floatplane sends plain text and a timestamp; likes are the like count, not the score. */
    fun comment(c: CommentDto, ownerId: String?, replies: CommentsPage.Cursor?) = Comment(
        id = c.id,
        author = c.user.username,
        avatarUrl = c.user.profileImage?.pick(88),
        text = c.text.trim(),
        likes = c.interactionCounts?.like ?: c.likes,
        published = null,
        replyCount = c.totalReplies,
        pinned = c.pinDate != null,
        heartedByUploader = false,
        byUploader = ownerId != null && c.user.id == ownerId,
        replies = replies,
        postedAt = c.postDate?.let { runCatching { Instant.parse(it) }.getOrNull() },
    )

    /** The livestream URL: live variants carry no video metadata, the player's ABR picks. */
    fun liveUrl(delivery: DeliveryDto): String? = delivery.groups.firstNotNullOfOrNull { group ->
        group.variants.firstOrNull { it.enabled && it.url.isNotBlank() }?.let { v ->
            (v.origins ?: group.origins).firstOrNull()?.url?.trimEnd('/')?.plus(v.url)
        }
    }
}
