package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

/** A field's [text] while someone speaks into it: what is said goes at [cursor], between what was there, with the spaces it needs. */
public class SpokenText(text: String, cursor: Int) {
    private var before = text.take(cursor)
    private var after = text.drop(cursor)
    private var spoken = ""

    /** The last words, as they were given, and where they ended before they were said. */
    private var words = ""
    private var endBefore = before.length

    public val text: String get() = before + spoken + after

    /** After what was said. */
    public val cursor: Int get() = before.length + spoken.length

    /** Puts [words] in the place of what was said before them; the same words again change nothing. */
    public fun say(words: String) {
        endBefore = cursor
        if (words == this.words) return
        this.words = words
        // why: a field of one line would show a break as a box, and no model writes one that means anything
        val clean = words.replace('\n', ' ').trim()
        spoken = if (clean.isEmpty()) "" else gap(before.lastOrNull(), clean.first()) + clean + gap(clean.last(), after.firstOrNull())
    }

    /** Where [position] of the text before the last [say] is now: beside the same letters, or at the end of what is said when it was there or the words around it are gone. */
    public fun moved(position: Int): Int = if (position >= endBefore) position - endBefore + cursor else minOf(position, cursor)

    /** Takes what the person made of the text; false when they changed what was said, which is theirs from then on. */
    public fun follow(changed: String): Boolean {
        val old = text
        val same = old.commonPrefixWith(changed).length
        val end = old.drop(same).commonSuffixWith(changed.drop(same)).length
        val afterChange = old.length - end
        when {
            afterChange <= before.length -> before = changed.dropLast(old.length - before.length)
            same >= cursor -> after = changed.drop(cursor)
            else -> return false
        }
        return true
    }
}

/** What goes between [left] and [right] in a text. */
private fun gap(left: Char?, right: Char?): String {
    if (left == null || right == null || left.isWhitespace() || !right.isLetterOrDigit()) return ""
    return if (left.isSpaceless() || right.isSpaceless() || left in OPENING) "" else " "
}

private const val OPENING = "([{\"'“‘«¿¡/-"

/** The first and the last character of each script that writes without spaces between words. */
private val SPACELESS = listOf('\u0E00'..'\u0EFF', '\u1000'..'\u109F', '\u1780'..'\u17FF', '\u3000'..'\u30FF', '\u3400'..'\u9FFF', '\uF900'..'\uFAFF', '\uFF00'..'\uFFEF')

private fun Char.isSpaceless() = SPACELESS.any { this in it }
