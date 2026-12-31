package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import okio.Path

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

private const val MAX_SUBTITLES = 20
private const val MAX_SUBTITLE_BYTES = 5_000_000L

/** The subtitles kept with the file: a stranger can put any number of any size there. */
internal fun TorrentEntry.keptSubtitles(): List<TorrentSubtitle> = subtitles.filter { it.file.size <= MAX_SUBTITLE_BYTES }.take(MAX_SUBTITLES)

/** This subtitle as a track, written at [path]; its language is empty when unknown, so a pick of it is not taken for a language the next episode has too. */
internal fun TorrentSubtitle.at(path: Path): Subtitle = Subtitle(path.toString(), language.orEmpty(), cleanTorrentName(file.path.substringAfterLast('/').substringBeforeLast('.')), format = file.extension())

/** What a torrent's page shows: its [title], the [entries] in order, video first, and the [others], which nothing here plays. */
public data class TorrentContent(val title: String?, val entries: List<TorrentEntry>, val others: List<TorrentFile>) {
    override fun toString(): String = "TorrentContent"
}

private val VIDEO = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "mpg", "mpeg", "wmv", "flv", "ogv", "3gp")
private val AUDIO = setOf("mp3", "flac", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "wma", "ape", "aiff", "alac")
private val SUBTITLES = setOf("srt", "vtt", "ass", "ssa")

/** The name of the [index]th subtitle of a download that is named after [base]; [isKeptSubtitle] knows it again. */
internal fun TorrentSubtitle.keptName(base: String, index: Int): String = listOfNotNull(base, index, language, file.extension()).joinToString(".")

/** The name a subtitle has while it arrives. */
internal fun arrivingSubtitleName(base: String): String = "$base.sub.part"

/** Whether a file called [name] is a subtitle that the download named after [base] wrote, and not one the person put there. */
internal fun isKeptSubtitle(name: String, base: String): Boolean = name == arrivingSubtitleName(base) || (name.startsWith("$base.") && KEPT.matches(name.drop(base.length + 1)))

private val SAMPLE = Regex("""(?i)(^|[^a-z])sample([^a-z]|$)""")
private val SEASON_AND_NUMBER = listOf(Regex("""(?i)\bs(\d{1,2})[ ]?e(\d{1,3})(?:-?e\d{1,3})?\b"""), Regex("""(?i)\b(\d{1,2})x(\d{2,3})\b"""))
private val NUMBER = listOf(Regex("""(?i)\b(?:episode|epis[oó]dio|ep|e)[ ]?(\d{1,3})\b"""), Regex("""(?:^| )- (\d{1,3})(?:v\d)?(?= |$)"""), Regex("""^(\d{1,3})(?= - | |$)"""))
private val SEASON = Regex("""(?i)\b(?:season|temporada|(?<!['’])s)[ ]?(\d{1,2})\b""")
private val BRACKETS = Regex("""\[[^\]]*]|\{[^}]*\}""")

// why: what release names put after the title: the size of the picture, where it came from, how it was packed
private val PACKING = Regex(
    """(?i)[ (](?:\d{3,4}[pi]|[48]k|uhd|hdr(?:10)?|web(?:[ -]?(?:dl|rip))?|blu[ -]?ray|b[rd]rip|dvd(?:rip)?|hdtv|hdrip|x26[45]|h[ ]?26[45]|hevc|avc|av1|xvid|aac\d*|ac3|e?ac3|ddp?\d|dts|flac|remux|proper|repack|multi|dual[ -]audio|complete(?= (?:season|series|pack|collection|s\d|\d{3,4}p|web|blu|dvd|bd)|$))\b.*$""",
)

// why: greedy, since a title can hold a year of its own before the one it came out in
private val YEAR = Regex("""^(.+)[ (]+((?:19|20)\d{2})\)?(?= |$).*$""")
private val NUMBERS_AND_TEXT = Regex("""[0-9]+|[^0-9]+""")
private val LANGUAGE = Regex("""[a-z]{2,3}(?:-[A-Za-z]{2,4})?""")
private val KEPT = Regex("""\d{1,2}\.(?:${LANGUAGE.pattern}\.)?(?:${SUBTITLES.joinToString("|")})""")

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

/** The end of the file's name, one the app knows for an entry and its subtitles. */
internal fun TorrentFile.extension() = name().substringAfterLast('.', "").trim { it.isHidden() || it == ' ' }.lowercase()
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

/** A [name] that sorts as a person reads it: 2 before 10. */
private class NaturalName(name: String) : Comparable<NaturalName> {
    private val parts = NUMBERS_AND_TEXT.findAll(name.lowercase()).map { it.value }.toList()

    override fun compareTo(other: NaturalName): Int {
        val (a, b) = parts.zip(other.parts).firstOrNull { it.first != it.second } ?: return parts.size - other.parts.size
        val (x, y) = a.trimStart('0') to b.trimStart('0')
        return if (a.isNumber() && b.isNumber() && x != y) compareValuesBy(x, y, { it.length }, { it }) else a.compareTo(b)
    }

    // why: isDigit() takes the digits of every script, whose order here would not be one, and sorting a stranger's names would fail
    private fun String.isNumber() = first() in '0'..'9'
}

private fun <T> List<T>.sortedByName(name: (T) -> String): List<T> = map { it to NaturalName(name(it)) }.sortedBy { it.second }.map { it.first }

/** Finds the video a subtitle belongs to by name, so a stranger's thousands of files cost one look-up each and not a comparison with every other. */
private class Owners(private val videos: List<TorrentFile>) {
    private val byName = videos.asReversed().associateBy { it.stem().lowercase() }
    private val byPlace = videos.asReversed().associateBy { it.folder() to it.stem().lowercase() }

    /** The video whose name [subtitle] starts with, first in the same folder, or whose folder it is in; else the only one there is. */
    fun of(subtitle: TorrentFile): TorrentFile? {
        val folder = subtitle.folder()
        val starts = starts(subtitle.stem().take(MAX_NAME * 2).lowercase())
        return starts.firstNotNullOfOrNull { byPlace[folder to it] }
            ?: starts.firstNotNullOfOrNull(byName::get)
            ?: folder.split('/').asReversed().firstNotNullOfOrNull { byName[it.lowercase()] }
            ?: videos.singleOrNull()
    }

    /** What [name] starts with, up to each sign between its words, the longest first. */
    private fun starts(name: String) = listOf(name) + name.indices.reversed().filter { it > 0 && !name[it].isLetterOrDigit() }.map(name::take)
}

private fun TorrentFile.folder() = path.substringBeforeLast('/', "")

private fun languageOf(subtitle: TorrentFile, video: TorrentFile): String? = subtitle.stem().takeIf { it.startsWith(video.stem(), ignoreCase = true) }?.drop(video.stem().length)?.split('.', '_', ' ')?.firstOrNull { LANGUAGE.matches(it) && it != "und" }

/** Whether a torrent's page has a use for this file: something that plays, or its subtitles. */
internal fun TorrentFile.isUsed(): Boolean = extension().let { it in VIDEO || it in AUDIO || it in SUBTITLES }

/** Sorts out the [files] of the torrent called [name]: what plays, in the order of its episodes, with the subtitles of each video. */
public fun torrentContent(name: String?, files: List<TorrentFile>): TorrentContent {
    val media = files.filter { it.extension() in VIDEO || it.extension() in AUDIO }
    val played = media.filterNot { SAMPLE.containsMatchIn(it.path) }.ifEmpty { media }
    val videos = played.filter { it.extension() in VIDEO }
    val owners = Owners(videos)
    val subtitles = files.filter { it.extension() in SUBTITLES }.mapNotNull { s -> owners.of(s)?.let { it to s } }.groupBy({ it.first }, { it.second })
    val entries = played.map { file ->
        val place = placeOf(file)
        val kind = if (file.extension() in VIDEO) TorrentKind.VIDEO else TorrentKind.AUDIO
        TorrentEntry(file, kind, place.title, place.season, place.number, subtitles[file].orEmpty().sortedByName { it.path }.map { TorrentSubtitle(it, languageOf(it, file)) })
    }.sortedByName { it.file.path }.sortedWith(compareBy<TorrentEntry> { it.kind }.thenBy { it.season ?: Int.MAX_VALUE }.thenBy { it.number ?: Int.MAX_VALUE })
    val shown = entries.flatMapTo(mutableSetOf()) { entry -> entry.subtitles.map { it.file } + entry.file }
    val title = name?.let(::torrentTitle) ?: files.firstOrNull()?.let { first -> first.path.substringBefore('/', "").ifEmpty { null }?.let(::torrentTitle) ?: torrentTitle(first.stem()) }
    return TorrentContent(title, entries, files.filterNot { it in shown })
}
