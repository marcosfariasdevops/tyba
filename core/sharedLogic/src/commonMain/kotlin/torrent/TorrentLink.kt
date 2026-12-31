package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

private const val SCHEME = "magnet:?"
private const val PREFIX = "magnet:"

/** The longest magnet link taken. */
public const val MAX_TORRENT_LINK: Int = 64 * 1024

/** The longest link kept with each entry of a torrent in the history, the queue and the playlists. */
private const val MAX_SHORT_LINK = 4 * 1024
private const val ID_LENGTH = 40
private const val BASE32_LENGTH = 32
private const val BASE32_BITS = 5
private const val HEX_BITS = 4
private const val HEX_RADIX = 16
private const val ESCAPE_LENGTH = 3
private const val BASE32 = "abcdefghijklmnopqrstuvwxyz234567"
private val HEX_ID = Regex("[0-9a-f]{40}")

// why: 12 names SHA-256 and 20 its 32 bytes, the only hash a v2 torrent has
private val V2_ID = Regex("1220([0-9a-f]{64})")
private val TRACKER = Regex("""tr(\.\d+)?""")
private val TOPIC = Regex("""xt(\.\d+)?""")

/** A magnet link: the torrent's [id] (see [Torrent.id]) and the [name] it gives, cleaned. */
public class TorrentLink internal constructor(public val magnet: String, public val id: String, public val name: String?) {
    public val source: TorrentSource get() = TorrentSource.Link(magnet)

    // why: the link never reaches a log or a crash report (ADR 0028)
    override fun toString(): String = "TorrentLink"
}

/** This link with only what finds the torrent: its hashes, its name and as many of its trackers as fit; null when nothing short does. */
internal fun TorrentLink.short(): TorrentLink? {
    val fields = magnet.drop(SCHEME.length).split('&').groupBy { it.substringBefore('=').lowercase() }
    val kept = StringBuilder(SCHEME)
    for (field in fields.filterKeys(TOPIC::matches).values.flatten() + fields["dn"].orEmpty().take(1) + fields.filterKeys(TRACKER::matches).values.flatten()) {
        if (kept.length + field.length >= MAX_SHORT_LINK) continue
        if (!kept.endsWith('?')) kept.append('&')
        kept.append(field)
    }
    return torrentLink(kept.toString())?.takeIf { it.id == id }
}

/** Whether [text] is meant as a magnet link, well formed or not. */
public fun looksLikeTorrentLink(text: String): Boolean = text.trimStart().startsWith(PREFIX, ignoreCase = true)

/** Reads [text] as one magnet link of a torrent; null when it is anything else. */
public fun torrentLink(text: String): TorrentLink? {
    val magnet = text.trim()
    if (magnet.length > MAX_TORRENT_LINK || !magnet.startsWith(SCHEME, ignoreCase = true) || magnet.any { it.isWhitespace() }) return null
    val fields = magnet.drop(SCHEME.length).split('&').map { it.substringBefore('=').lowercase() to it.substringAfter('=', "") }
    val topics = fields.filter { TOPIC.matches(it.first) }.map { decoded(it.second).lowercase() }
    val id = topics.firstNotNullOfOrNull { t -> t.takeIf { it.startsWith("urn:btih:") }?.removePrefix("urn:btih:")?.let(::firstVersion) }
        ?: topics.firstNotNullOfOrNull { t -> t.takeIf { it.startsWith("urn:btmh:") }?.removePrefix("urn:btmh:")?.let(V2_ID::matchEntire)?.groupValues?.get(1)?.take(ID_LENGTH) }
        ?: return null
    return TorrentLink(magnet, id, fields.firstOrNull { it.first == "dn" }?.let { cleanTorrentName(decoded(it.second)) })
}

/** The 40 hexadecimal digits of [hash], which may be written in base32. */
private fun firstVersion(hash: String): String? = when {
    HEX_ID.matches(hash) -> hash

    hash.length == BASE32_LENGTH && hash.all { it in BASE32 } ->
        hash.map { BASE32.indexOf(it).toString(2).padStart(BASE32_BITS, '0') }.joinToString("").chunked(HEX_BITS).joinToString("") { it.toInt(2).toString(HEX_RADIX) }

    else -> null
}

/** [text] of a query, percent-decoded as UTF-8; a percent sign that starts no escape stays. */
private fun decoded(text: String): String {
    val bytes = mutableListOf<Byte>()
    var i = 0
    val raw = text.replace('+', ' ').encodeToByteArray()
    while (i < raw.size) {
        val code = if (raw[i] == '%'.code.toByte() && i + 2 < raw.size) raw.decodeToString(i + 1, i + ESCAPE_LENGTH).takeIf { it.all { c -> c.isHexDigit() } }?.toInt(HEX_RADIX) else null
        bytes += code?.toByte() ?: raw[i]
        i += if (code == null) 1 else ESCAPE_LENGTH
    }
    return bytes.toByteArray().decodeToString()
}

private fun Char.isHexDigit() = this in '0'..'9' || lowercaseChar() in 'a'..'f'
