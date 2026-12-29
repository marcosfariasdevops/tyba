package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One search over stored items (docs/library.md), with one meaning in Recent, the Inbox and the collection: every word of [text] is found in at
 * least one of an item's texts, ignoring case and diacritics. A blank [text] finds everything.
 */
public class TextSearch(text: String) {
    private val words: List<String> = foldText(text).split(' ', '\t', '\n').filter { it.isNotBlank() }.map { it.take(MAX_WORD) }.distinct()

    /** Whether there is nothing to search for, so every item is found. */
    public val isBlank: Boolean get() = words.isEmpty()

    /** Whether an item with these [texts] is found; a null one holds no word. */
    public fun matches(vararg texts: String?): Boolean = matches(texts.asList())

    /** Whether an item with these [texts] is found; a null one holds no word. */
    public fun matches(texts: List<String?>): Boolean {
        if (isBlank) return true
        val folded = texts.mapNotNull { it?.let(::foldText) }
        return words.all { word -> folded.any { word in it } }
    }

    // why: SQLite's LIKE folds the case of ASCII only and no diacritics, so each letter becomes a class of its forms, which GLOB matches one by one

    /**
     * The words for a query that must find each of them, as a JSON object: each word's SQLite GLOB pattern, to the word itself when it is ASCII alone,
     * which `instr` then finds in the lower case of a text of ASCII alone, else to null.
     */
    internal fun globs(): String = JsonObject(
        words.associate { word -> word.map(::globOf).joinToString(separator = "", prefix = "*", postfix = "*") to JsonPrimitive(word.takeIf(::isPlain)) },
    ).toString()
}

/** How long a list waits after a letter is typed before it searches, so a word typed at once is one search. */
public const val TYPING_PAUSE_MILLIS: Long = 200L

// why: SQLite takes a GLOB pattern of 50,000 bytes at most and a letter's class is up to about 180, so a long pasted word is looked for by its start
private const val MAX_WORD = 200

// why: commonMain has no Unicode normalizer; this folds the Latin letters with diacritics to their base letter, one char to one char
private const val ACCENTED = "àáâãäåāăąçćĉċčďđèéêëēĕėęěĝğġģĥħìíîïĩīĭįıĵķĺļľŀłñńņňòóôõöøōŏőŕŗřśŝşšţťŧùúûüũūŭůűųŵýÿŷźżž" +
    "ảạấầẩẫậắằẳẵặẻẽẹếềểễệỉịỏọốồổỗộơớờởỡợủụưứừửữựỳỷỹỵ" +
    "ǎǟǡǻȁȃȧḁḃḅḇḉḋḍḏḑḓȅȇȩḕḗḙḛḝḟǧǵḡȟḣḥḧḩḫẖǐȉȋḭḯǰǩḱḳḵḷḹḻḽḿṁṃǹṅṇṉṋǒǫǭȍȏȫȭȯȱṍṏṑṓṕṗȑȓṙṛṝṟșṡṣṥṧṩțṫṭṯṱẗǔǖǘǚǜȕȗṳṵṷṹṻṽṿẁẃẅẇẉẘẋẍȳẏẙẑẓẕ"
private const val BASE = "aaaaaaaaacccccddeeeeeeeeegggghhiiiiiiiiijklllllnnnnooooooooorrrsssstttuuuuuuuuuuwyyyzzz" +
    "aaaaaaaaaaaaeeeeeeeeiiooooooooooooouuuuuuuuyyyy" +
    "aaaaaaaabbbcdddddeeeeeeeefggghhhhhhhiiiiijkkkkllllmmmnnnnnooooooooooooopprrrrrrssssssttttttuuuuuuuuuuuuvvwwwwwwxxyyyzzz"

// why: a GLOB pattern takes 50,000 bytes at most, and the class of a letter's cases is up to about 10
private const val MAX_PHRASE = 4_000

/** The SQLite GLOB pattern of a text that holds [text] as it is but for case, of any letter, where `lower` and `LIKE` fold ASCII alone. */
internal fun caseGlob(text: String): String = text.take(MAX_PHRASE).map { c ->
    val forms = linkedSetOf(c, c.lowercaseChar(), c.uppercaseChar(), c.uppercaseChar().lowercaseChar())
    globClass(forms, c)
}.joinToString(separator = "", prefix = "*", postfix = "*")

/** [forms] as one class of a GLOB pattern, or [c] alone, a wildcard taken literally. */
private fun globClass(forms: Set<Char>, c: Char): String = when {
    forms.size > 1 -> forms.joinToString(separator = "", prefix = "[", postfix = "]")
    c in GLOB_WILDCARDS -> "[$c]"
    else -> c.toString()
}

/** [text] in lower case without diacritics, for a match that ignores both. */
internal fun foldText(text: String): String = buildString(text.length) {
    for (c in text.lowercase()) {
        if (c in '̀'..'ͯ') continue
        val i = ACCENTED.indexOf(c)
        append(if (i >= 0) BASE[i] else c)
    }
}

/** The GLOB pattern of one char of a folded word: every form [foldText] folds to it, or the char itself, a wildcard taken literally. */
private fun globOf(c: Char): String {
    val forms = linkedSetOf(c, c.uppercaseChar())
    ACCENTED.forEachIndexed { i, accented ->
        if (BASE[i] == c) {
            forms += accented
            forms += accented.uppercaseChar()
        }
    }
    // why: the one capital whose lower case is two chars, so no table pairs it with its base letter
    if (c == 'i') forms += 'İ'
    return globClass(forms, c)
}

private const val GLOB_WILDCARDS = "*?["

private fun isPlain(word: String): Boolean = word.all { it.code in 1..MAX_ASCII }

private const val MAX_ASCII = 127
