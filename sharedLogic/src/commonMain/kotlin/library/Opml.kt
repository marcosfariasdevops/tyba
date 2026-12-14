package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser

public data class OpmlFeed(val xmlUrl: String, val title: String, val htmlUrl: String?)
public data class Opml(val feeds: List<OpmlFeed>, val folders: List<Pair<String, List<String>>>)

private fun Element.attrOf(name: String): String? = attributes().firstOrNull { it.key.equals(name, true) }?.value?.takeIf { it.isNotBlank() }

public fun parseOpml(xml: String): Opml {
    val root = Ksoup.parse(xml, parser = Parser.xmlParser()).children().firstOrNull()
    require(root != null && root.tagName().equals("opml", true)) { "not an OPML file" }
    val feeds = LinkedHashMap<String, OpmlFeed>()
    val folders = LinkedHashMap<String, MutableList<String>>()
    fun walk(e: Element, folder: String?) {
        for (o in e.children().filter { it.tagName().equals("outline", true) }) {
            val xmlUrl = o.attrOf("xmlUrl")
            if (xmlUrl != null) {
                feeds.getOrPut(xmlUrl) { OpmlFeed(xmlUrl, o.attrOf("title") ?: o.attrOf("text") ?: xmlUrl, o.attrOf("htmlUrl")) }
                if (folder != null) folders.getOrPut(folder) { mutableListOf() }.let { if (xmlUrl !in it) it += xmlUrl }
            } else {
                walk(o, o.attrOf("text") ?: o.attrOf("title") ?: folder)
            }
        }
    }
    root.children().filter { it.tagName().equals("body", true) }.forEach { walk(it, null) }
    return Opml(feeds.values.toList(), folders.map { it.key to it.value.toList() })
}

public fun youtubeChannelFromFeedUrl(xmlUrl: String): String? {
    val m = Regex("^https?://([^/?#]+)/feeds/videos\\.xml\\?([^#]*)", RegexOption.IGNORE_CASE).find(xmlUrl) ?: return null
    val host = m.groupValues[1].lowercase().substringBefore(':')
    if (host != "youtube.com" && !host.endsWith(".youtube.com")) return null
    return m.groupValues[2].split('&').map { it.split('=', limit = 2) }
        .firstOrNull { it[0] == "channel_id" && it.size == 2 && it[1].isNotEmpty() }?.get(1)
}

private fun keyOf(xmlUrl: String) = youtubeChannelFromFeedUrl(xmlUrl)?.let { SubKey(YOUTUBE_SOURCE, it) } ?: SubKey(RSS_SOURCE, xmlUrl)

public suspend fun Library.importOpml(xml: String): ImportResult {
    val opml = parseOpml(xml)
    val urls = opml.feeds.map { it.xmlUrl }.toSet().mapNotNull { u -> runCatching { normalizeFeedUrl(u) }.getOrNull()?.let { u to it } }.toMap()
    val valid = opml.feeds.filter { it.xmlUrl in urls }
    val subs = valid.map { f ->
        val k = keyOf(urls.getValue(f.xmlUrl))
        Subscription(k.source, k.creatorId, name = f.title, url = f.htmlUrl)
    }
    val groups = opml.folders.map { (name, xs) -> name to xs.mapNotNull { urls[it] }.map(::keyOf) }
    return subscriptions.importAll(subs, groups, skipped = opml.feeds.size - valid.size)
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/**
 * [membersOf]: a group's channels as it holds them now, each once, a ticked media link's followed members among them (ADR 0006); a rule group
 * is written as a plain folder of them (docs/library.md), all-channels groups not at all.
 */
public fun writeOpml(subs: List<Subscription>, groups: List<Group>, membersOf: (Long) -> List<Subscription>): String {
    fun feedUrl(s: Subscription) = when (s.source) {
        RSS_SOURCE -> s.creatorId
        YOUTUBE_SOURCE -> "https://www.youtube.com/feeds/videos.xml?channel_id=${s.creatorId}"
        else -> null
    }
    fun line(s: Subscription, indent: String): String? {
        val x = feedUrl(s) ?: return null
        return "$indent<outline type=\"rss\" text=\"${esc(s.name)}\" title=\"${esc(s.name)}\" xmlUrl=\"${esc(x)}\"" +
            (s.url?.let { " htmlUrl=\"${esc(it)}\"" } ?: "") + "/>"
    }
    val folders = groups.sortedBy { it.position }.filter { !it.allChannels }.map { it to membersOf(it.id) }
    val grouped = folders.flatMap { (_, ms) -> ms.map { it.key } }.toSet()
    val out = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>tyba subscriptions</title></head>\n<body>\n")
    for ((g, ms) in folders) {
        val lines = ms.mapNotNull { line(it, "    ") }
        out.append("  <outline text=\"${esc(g.name)}\" title=\"${esc(g.name)}\">\n")
        lines.forEach { out.append(it).append('\n') }
        out.append("  </outline>\n")
    }
    subs.filter { it.key !in grouped }.mapNotNull { line(it, "  ") }.forEach { out.append(it).append('\n') }
    return out.append("</body>\n</opml>\n").toString()
}

public suspend fun Library.exportOpml(): String = db.groupModel().let { m -> writeOpml(m.subscriptions, m.groups, m::membersOf) }
