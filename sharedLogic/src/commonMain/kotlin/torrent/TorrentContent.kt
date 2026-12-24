package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

private const val MAX_NAME = 200
private const val MAX_YEAR_DIGITS = 4

public enum class TorrentKind { VIDEO, AUDIO }

/** A subtitle file of a torrent and the [language] tag its name carries, if any. */
public data class TorrentSubtitle(val file: TorrentFile, val language: String?) {
    override fun toString(): String = "TorrentSubtitle"
}

/** One file to watch or hear. [title] is null when its name only gives its place, the [number] in its [season]. */
public data class TorrentEntry(val file: TorrentFile, val kind: TorrentKind, val title: String?, val season: Int?, val number: Int?, val subtitles: List<TorrentSubtitle>) {
    override fun toString(): String = "TorrentEntry"
}

/** What a torrent's page shows: its [title], the [entries] in order, video first, and the [others], which nothing here plays. */
public data class TorrentContent(val title: String?, val entries: List<TorrentEntry>, val others: List<TorrentFile>) {
    override fun toString(): String = "TorrentContent"
}

private val VIDEO = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "mpg", "mpeg", "wmv", "flv", "ogv", "3gp")
private val AUDIO = setOf("mp3", "flac", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "wma", "ape", "aiff", "alac")
private val SUBTITLES = setOf("srt", "vtt", "ass", "ssa")

private val SAMPLE = Regex("""(?i)(^|[^a-z])sample([^a-z]|$)""")
private val SEASON_AND_NUMBER = listOf(Regex("""(?i)\bs(\d{1,2})[ ]?e(\d{1,3})(?:-?e\d{1,3})?\b"""), Regex("""(?i)\b(\d{1,2})x(\d{2,3})\b"""))
private val NUMBER = listOf(Regex("""(?i)\b(?:episode|epis[oó]dio|ep|e)[ ]?(\d{1,3})\b"""), Regex("""(?:^| )- (\d{1,3})(?:v\d)?(?= |$)"""), Regex("""^(\d{1,3})(?= - | |$)"""))
private val SEASON = Regex("""(?i)\b(?:season|temporada|s)[ ]?(\d{1,2})\b""")
private val BRACKETS = Regex("""\[[^\]]*]|\{[^}]*\}""")

// why: what release names put after the title: the size of the picture, where it came from, how it was packed
private val PACKING = Regex(
    """(?i)[ (](?:\d{3,4}[pi]|[48]k|uhd|hdr(?:10)?|web(?:[ -]?(?:dl|rip))?|blu[ -]?ray|b[rd]rip|dvd(?:rip)?|hdtv|hdrip|x26[45]|h[ ]?26[45]|hevc|avc|av1|xvid|aac\d*|ac3|e?ac3|ddp?\d|dts|flac|remux|proper|repack|multi|dual[ -]audio|complete)\b.*$""",
)
private val YEAR = Regex("""^(.+?)[ (]+((?:19|20)\d{2})\)?(?= |$).*$""")
private val DIGITS = Regex("""\d+|\D+""")
private val LANGUAGE = Regex("""[a-z]{2,3}(?:-[A-Za-z]{2,4})?""")

// why: characters nobody sees, among them those that turn the reading direction and disguise a name
private fun Char.isHidden() = isISOControl() || category == CharCategory.FORMAT || category == CharCategory.LINE_SEPARATOR || category == CharCategory.PARAGRAPH_SEPARATOR || category == CharCategory.PRIVATE_USE

/** [raw], a name from a stranger, fit for the screen: one line, nothing hidden, at most 200 characters; null when nothing is left. */
public fun cleanTorrentName(raw: String): String? {
    // why: more than this is never shown, and a hostile name can be megabytes long
    val line = raw.take(MAX_NAME * 2).map { if (it.isHidden()) ' ' else it }.joinToString("").split(' ').filter { it.isNotBlank() }.joinToString(" ")
    val short = line.take(MAX_NAME)
    return (if (short.lastOrNull()?.isHighSurrogate() == true) short.dropLast(1) else short).trim().ifEmpty { null }
}

private fun TorrentFile.name() = path.substringAfterLast('/')
private fun TorrentFile.extension() = name().substringAfterLast('.', "").trim { it.isHidden() || it == ' ' }.lowercase()
private fun TorrentFile.stem() = name().substringBeforeLast('.')

/** [raw] with the dots and underscores of a file name as spaces. */
private fun words(raw: String): String = cleanTorrentName(BRACKETS.replace(raw.take(MAX_NAME * 2), " ").replace('_', ' ').let { if (' ' in it.trim()) it.replace(Regex("""(?<=\d)\. """), " ") else it.replace('.', ' ') }).orEmpty()

private fun withoutPacking(words: String) = PACKING.replace(words, "").trim(' ', '-', '.', '(')

/** The title in a torrent's [name]: without how it was packed, and with the year of a film in parentheses. */
public fun torrentTitle(name: String): String? {
    val words = words(name)
    val place = (SEASON_AND_NUMBER + SEASON).firstNotNullOfOrNull { it.find(words) }?.range?.first?.takeIf { it > 0 }
    val title = withoutPacking(place?.let(words::take) ?: words)
    val dated = YEAR.matchEntire(title)
    return (dated?.let { "${it.groupValues[1].trim(' ', '-')} (${it.groupValues[2].take(MAX_YEAR_DIGITS)})" } ?: title).ifEmpty { cleanTorrentName(name) }
}

private class Place(val season: Int?, val number: Int?, val title: String?)

private fun placeOf(file: TorrentFile): Place {
    val words = words(file.stem())
    val folderSeason = file.path.substringBeforeLast('/', "").split('/').asReversed().firstNotNullOfOrNull { SEASON.find(words(it)) }?.groupValues?.get(1)?.toInt()
    SEASON_AND_NUMBER.firstNotNullOfOrNull { it.find(words) }?.let { return Place(it.groupValues[1].toInt(), it.groupValues[2].toInt(), after(words, it)) }
    NUMBER.firstNotNullOfOrNull { it.find(words) }?.let { return Place(folderSeason, it.groupValues[1].toInt(), after(words, it)) }
    return Place(folderSeason, null, torrentTitle(file.stem()))
}

private fun after(words: String, place: MatchResult) = withoutPacking(" " + words.substring(place.range.last + 1).trim(' ', '-', '.')).trim().ifEmpty { null }

/** Orders names as a person reads them: 2 before 10. */
private object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        val left = DIGITS.findAll(a.lowercase()).map { it.value }.toList()
        val right = DIGITS.findAll(b.lowercase()).map { it.value }.toList()
        val differs = left.zip(right).firstOrNull { it.first != it.second } ?: return left.size - right.size
        val (x, y) = differs.first.trimStart('0') to differs.second.trimStart('0')
        return if (differs.first[0].isDigit() && differs.second[0].isDigit() && x != y) compareValuesBy(x, y, { it.length }, { it }) else differs.first.compareTo(differs.second)
    }
}

/** The video among [videos] that [subtitle] belongs to: the one whose name it starts with or whose folder it is in, or the only one there is. */
private fun owner(subtitle: TorrentFile, videos: List<TorrentFile>): TorrentFile? = videos.filter { v -> subtitle.stem().startsWith(v.stem(), ignoreCase = true) || subtitle.path.split('/').dropLast(1).any { it.equals(v.stem(), ignoreCase = true) } }.maxByOrNull { it.stem().length }
    ?: videos.singleOrNull()

private fun languageOf(subtitle: TorrentFile, video: TorrentFile): String? = subtitle.stem().takeIf { it.startsWith(video.stem(), ignoreCase = true) }?.drop(video.stem().length)?.split('.', '_', ' ')?.firstOrNull { LANGUAGE.matches(it) }

/** Sorts out the [files] of the torrent called [name]: what plays, in the order of its episodes, with the subtitles of each video. */
public fun torrentContent(name: String?, files: List<TorrentFile>): TorrentContent {
    val media = files.filter { it.extension() in VIDEO || it.extension() in AUDIO }
    val played = media.filterNot { SAMPLE.containsMatchIn(it.path) }.ifEmpty { media }
    val videos = played.filter { it.extension() in VIDEO }
    val subtitles = files.filter { it.extension() in SUBTITLES }.mapNotNull { s -> owner(s, videos)?.let { it to s } }.groupBy({ it.first }, { it.second })
    val entries = played.map { file ->
        val place = placeOf(file)
        val kind = if (file.extension() in VIDEO) TorrentKind.VIDEO else TorrentKind.AUDIO
        TorrentEntry(file, kind, place.title, place.season, place.number, subtitles[file].orEmpty().sortedWith(compareBy(NaturalOrder) { it.path }).map { TorrentSubtitle(it, languageOf(it, file)) })
    }.sortedWith(compareBy<TorrentEntry> { it.kind }.thenBy { it.season ?: Int.MAX_VALUE }.thenBy { it.number ?: Int.MAX_VALUE }.thenBy(NaturalOrder) { it.file.path })
    val shown = entries.flatMapTo(mutableSetOf()) { entry -> entry.subtitles.map { it.file } + entry.file }
    val title = name?.let(::torrentTitle) ?: files.firstOrNull()?.let { first -> first.path.substringBefore('/', "").ifEmpty { null }?.let(::torrentTitle) ?: torrentTitle(first.stem()) }
    return TorrentContent(title, entries, files.filterNot { it in shown })
}
