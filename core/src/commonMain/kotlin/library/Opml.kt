package io.gitlab.marcosfariasdev.tyba.core.library

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser

public data class OpmlFeed(val xmlUrl: String, val title: String, val htmlUrl: String?)
public data class Opml(val feeds: List<OpmlFeed>, val folders: List<Pair<String, List<String>>>)

private fun Element.attrOf(name: String): String? =
    attributes().firstOrNull { it.key.equals(name, true) }?.value?.takeIf { it.isNotBlank() }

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
            } else walk(o, o.attrOf("text") ?: o.attrOf("title") ?: folder)
        }
    }
    root.children().filter { it.tagName().equals("body", true) }.forEach { walk(it, null) }
    return Opml(feeds.values.toList(), folders.map { it.key to it.value.toList() })
}

public fun youtubeChannelFromFeedUrl(xmlUrl: String): String? {
    val m = Regex("^https?://([^/?#]+)/feeds/videos\\.xml\\?([^#]*)", RegexOption.IGNORE_CASE).find(xmlUrl) ?: return null
    if (!m.groupValues[1].lowercase().substringBefore(':').endsWith("youtube.com")) return null
    return m.groupValues[2].split('&').map { it.split('=', limit = 2) }
        .firstOrNull { it[0] == "channel_id" && it.size == 2 && it[1].isNotEmpty() }?.get(1)
}

private fun keyOf(xmlUrl: String) = youtubeChannelFromFeedUrl(xmlUrl)?.let { SubKey(YOUTUBE_SOURCE, it) } ?: SubKey(RSS_SOURCE, xmlUrl)

public suspend fun Library.importOpml(xml: String): ImportResult {
    val opml = parseOpml(xml)
    val subs = opml.feeds.map { f ->
        val k = keyOf(f.xmlUrl)
        Subscription(k.source, k.creatorId, name = f.title, url = f.htmlUrl)
    }
    return subscriptions.importAll(subs, opml.folders.map { (name, urls) -> name to urls.map(::keyOf) })
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

public fun writeOpml(subs: List<Subscription>, groups: List<Group>, members: List<GroupMember>): String {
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
    val bySub = subs.associateBy { it.key }
    val listed = groups.filter { it.listsChannels }.map { it.id }.toSet()
    val grouped = members.filter { it.groupId in listed }.map { SubKey(it.source, it.creatorId) }.toSet()
    val out = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>tyba subscriptions</title></head>\n<body>\n")
    for (g in groups.sortedBy { it.position }.filter { it.listsChannels }) {
        val lines = members.filter { it.groupId == g.id }.mapNotNull { bySub[SubKey(it.source, it.creatorId)] }.mapNotNull { line(it, "    ") }
        out.append("  <outline text=\"${esc(g.name)}\" title=\"${esc(g.name)}\">\n")
        lines.forEach { out.append(it).append('\n') }
        out.append("  </outline>\n")
    }
    subs.filter { it.key !in grouped }.mapNotNull { line(it, "  ") }.forEach { out.append(it).append('\n') }
    return out.append("</body>\n</opml>\n").toString()
}

public suspend fun Library.exportOpml(): String = writeOpml(db.subscriptions().list(), db.groups().list(), db.groups().listMembers())
