package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

/**
 * What a name says of an entry: the work's [title] (empty when it says none), the season or volume when it says one, and the entry's [number],
 * which for a file that is a [whole] volume is the volume's.
 */
internal data class EntryName(val title: String, val section: Int?, val number: Double, val whole: Boolean = false)

private const val BEFORE = "(?<![\\p{L}\\p{N}])"
private const val NUMBER = "([0-9]{1,4}(?:[.,][0-9])?)(?![0-9])"

private const val SEASON_WORD = "(?:season|temporada|temp)"
private const val EPISODE_WORD = "(?:episode|epis[oó]dio|ep|eps|chapter|cap[ií]tulo|cap)"

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/** `S02E05`, `T02E05`, `2x05`: both numbers in one word. */
private val both = listOf(
    pattern("$BEFORE[st]([0-9]{1,2})[ .:-]*ep?[ .]*$NUMBER"),
    pattern("$BEFORE([0-9]{1,2})x([0-9]{2})(?![0-9])"),
)
private val season = listOf(pattern("$BEFORE$SEASON_WORD[ .:#-]*([0-9]{1,2})(?![0-9])"), pattern("$BEFORE([0-9]{1,2})[ ]?(?:ª|º|a|st|nd|rd|th)?[ ]$SEASON_WORD(?![\\p{L}])"))
private val episode = pattern("$BEFORE$EPISODE_WORD[ .:#-]*$NUMBER")
private val volume = pattern("$BEFORE(?:volume|vol|v)[ .:#-]*([0-9]{1,3})(?![0-9])")
private val chapter = listOf(episode, pattern("$BEFORE(?:ch|c)[ .:#-]*$NUMBER"))

/** `[Group] Title - 05`, as fan translations are named. */
private val afterGroup = pattern("^\\[[^\\]]+].*? - ([0-9]{1,4})(?:v[0-9])?(?= *(?:$|[\\[(]))")

/** `Title 012 (2024)` and `Title #12`, as comics are named. */
private val last = pattern("(?:^|[ #])([0-9]{1,4}(?:[.,][0-9])?)(?= *(?:$|[\\[(]))")

private val extension = Regex("\\.[A-Za-z0-9]{2,4}$")
private val bracketed = Regex("\\[[^\\]]*]|\\([^)]*\\)")
private val label = pattern("^(?:s[eé]rie|series|anime|show|title|t[ií]tulo|nome|name|manga)[ ]*:")
private val hashtag = Regex("#([\\p{L}\\p{N}_]+)")
private val humps = Regex("(?<=[\\p{Ll}])(?=\\p{Lu})")
private val blanks = Regex("[ \\t]+")
private val YEARS = 1900..2099

/** The entry that a [fileName] and the [text] under it name, the file first; null when neither does. A comic's bare last number is its chapter. */
internal fun entryNameOf(fileName: String, text: String, comic: Boolean): EntryName? {
    val names = listOf(fileName.replace(extension, "").words(), text.lines().joinToString("\n") { it.words() }).mapNotNull { nameIn(it, comic) }
    val first = names.firstOrNull() ?: return null
    // why: "S02E05.mkv" under a text with the work's name
    val titled = names.firstOrNull { it.title.isNotEmpty() && it.number == first.number } ?: return first
    return first.copy(title = first.title.ifEmpty { titled.title }, section = first.section ?: titled.section)
}

/** A line with blanks between its words, whatever stood for them. */
private fun String.words(): String {
    val tagged = hashtag.replace(this) {
        it.groupValues[1].let { tag ->
            if ('_' in tag) {
                tag.replace('_', ' ')
            } else if (tag.all(Char::isDigit)) {
                "#$tag"
            } else {
                humps.replace(tag, " ")
            }
        }
    }
    val spaced = if (' ' in tagged.trim()) tagged else tagged.replace('.', ' ')
    return spaced.replace('_', ' ').replace(blanks, " ").trim()
}

private fun nameIn(text: String, comic: Boolean): EntryName? = if (comic) chapterIn(text) else episodeIn(text)

private fun episodeIn(text: String): EntryName? {
    both.firstNotNullOfOrNull { it.find(text) }?.let { found -> return EntryName(titleBefore(text, found.range.first), found.groupValues[1].toInt(), found.groupValues[2].decimal()) }
    val part = season.firstNotNullOfOrNull { it.find(text) }
    val found = episode.find(text) ?: afterGroup.find(text) ?: return null
    val number = found.groupValues[1].decimal()
    if (number.toInt() in YEARS) return null
    // why: a name that starts with its [group] is found whole, up to its number
    val end = if (text.startsWith('[') && found.range.first == 0) text.lastIndexOf(" - ", found.range.last) else found.range.first
    val title = titleBefore(text, minOf(end, part?.range?.first ?: end))
    // why: "05 Episode 5" has its place in a folder before it, and no title
    return EntryName(if (title.toDoubleOrNull() == number) "" else title, part?.groupValues?.get(1)?.toInt(), number)
}

private fun chapterIn(text: String): EntryName? {
    val part = volume.find(text)
    // why: "Title v2 001 (2013)" has the bare number of its chapter after its volume, and the volume's own number is none
    val found = chapter.firstNotNullOfOrNull { it.find(text) } ?: last.find(text, (part?.range?.last ?: -1) + 1)?.takeIf { it.groupValues[1].decimal().toInt() !in YEARS }
    if (found != null) return EntryName(titleBefore(text, minOf(found.range.first, part?.range?.first ?: Int.MAX_VALUE)), part?.groupValues?.get(1)?.toInt(), found.groupValues[1].decimal())
    // why: a file that is a whole volume is the entry itself
    return part?.let { EntryName(titleBefore(text, it.range.first), null, it.groupValues[1].decimal(), whole = true) }
}

private fun String.decimal(): Double = replace(',', '.').toDouble()

/** The work's title in what stands before its numbers: the first line with a letter, without what is around it. */
private fun titleBefore(text: String, end: Int): String = text.take(end).lineSequence()
    .map { line -> line.replace(bracketed, " ").trimMarks().replace(label, "").trimMarks().replace(blanks, " ") }
    .firstOrNull { line -> line.any { it.isLetterOrDigit() } }.orEmpty()

private fun String.trimMarks(): String = trim { !it.isLetterOrDigit() && it != '!' && it != '?' }
