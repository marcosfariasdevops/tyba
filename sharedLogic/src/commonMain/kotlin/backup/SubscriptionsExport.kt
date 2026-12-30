package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** A subscription file for other apps: its [text], the [channels] in it, and how many subscriptions were [leftOut] since they are no YouTube channel. */
public class SubscriptionsExport(public val text: String, public val channels: Int, public val leftOut: Int)

private val channelId = Regex("UC[A-Za-z0-9_-]+")

/** The id of the YouTube channel this follows, through its source or its feed; null for anything else. */
private val Subscription.youtubeId: String?
    get() = when (source) {
        YOUTUBE_SOURCE -> creatorId.takeIf { kind == SubscriptionKind.CHANNEL }
        RSS_SOURCE -> youtubeChannelFromFeedUrl(creatorId)
        else -> null
    }?.takeIf(channelId::matches)

private class YouTubeChannel(val id: String, val name: String) {
    val url: String get() = "https://www.youtube.com/channel/$id"
}

private fun exportChannels(subs: List<Subscription>, write: (List<YouTubeChannel>) -> String): SubscriptionsExport {
    val all = subs.mapNotNull { s -> s.youtubeId?.let { YouTubeChannel(it, s.name) } }
    val channels = all.distinctBy { it.id }
    return SubscriptionsExport(write(channels), channels.size, subs.size - all.size)
}

private fun csvCell(s: String): String = if (s.any { it in "\",\r\n" }) "\"${s.replace("\"", "\"\"")}\"" else s

/** The YouTube channels of [subs] as the `subscriptions.csv` of YouTube Takeout. */
internal fun youtubeCsv(subs: List<Subscription>): SubscriptionsExport = exportChannels(subs) { channels ->
    channels.joinToString("", "Channel Id,Channel Url,Channel Title\n") { "${it.id},${it.url},${csvCell(it.name)}\n" }
}

/** The YouTube channels of [subs] as NewPipe's own subscription export. */
internal fun newPipeJson(subs: List<Subscription>): SubscriptionsExport = exportChannels(subs) { channels ->
    buildJsonObject {
        // why: the version is of the app that wrote the file, and this is not NewPipe
        put("app_version", "")
        put("app_version_int", 0)
        putJsonArray("subscriptions") {
            for (c in channels) {
                addJsonObject {
                    put("service_id", YOUTUBE_SERVICE)
                    put("url", c.url)
                    put("name", c.name)
                }
            }
        }
    }.toString()
}
