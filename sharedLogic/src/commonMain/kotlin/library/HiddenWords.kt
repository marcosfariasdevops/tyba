package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * One entry of Settings › Distractions › Hidden words (ADR 0026). A plain [text] matches whole words, ignoring case and diacritics;
 * a [regex] is searched in the text as written, ignoring case. The title is always matched; the channel name too when [inChannel].
 */
@Serializable
public data class HiddenWord(val text: String, val regex: Boolean = false, val inChannel: Boolean = false) {
    /** Throws [IllegalArgumentException] for an empty entry or a regex that does not compile. */
    public fun validate() {
        require(text.isNotBlank()) { "The hidden word is empty" }
        if (regex) {
            try {
                Regex(text)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid regex: $text")
            }
        }
    }
}

/** A channel the user hid from search, Explore and Up next; [name] is kept to list it in Settings. */
@Serializable
public data class HiddenChannel(val source: String, val creatorId: String, val name: String) {
    val key: SubKey get() = SubKey(source, creatorId)
}

private val wordsCodec = ListSerializer(HiddenWord.serializer())
private val channelsCodec = ListSerializer(HiddenChannel.serializer())

public val HiddenWordsPref: Pref<List<HiddenWord>> = Pref(
    "distractions.hiddenWords",
    PrefScope.SYNCED,
    emptyList(),
    { Json.encodeToString(wordsCodec, it) },
) { runCatching { Json.decodeFromString(wordsCodec, it) }.getOrNull() }

public val HiddenChannelsPref: Pref<List<HiddenChannel>> = Pref(
    "distractions.hiddenChannels",
    PrefScope.SYNCED,
    emptyList(),
    { Json.encodeToString(channelsCodec, it) },
) { runCatching { Json.decodeFromString(channelsCodec, it) }.getOrNull() }

/** The [HiddenWord] list with its regexes compiled once. An entry that does not compile (a hand-edited backup) matches nothing. */
public class HiddenMatcher(words: List<HiddenWord>) {
    private class Compiled(val inChannel: Boolean, val test: (String) -> Boolean)

    private val compiled = words.mapNotNull { w ->
        if (w.text.isBlank()) return@mapNotNull null
        if (w.regex) {
            val r = runCatching { Regex(w.text, RegexOption.IGNORE_CASE) }.getOrNull() ?: return@mapNotNull null
            Compiled(w.inChannel) { r.containsMatchIn(it) }
        } else {
            val needle = fold(w.text.trim())
            Compiled(w.inChannel) { containsWord(fold(it), needle) }
        }
    }

    public val isEmpty: Boolean get() = compiled.isEmpty()

    public fun matches(title: String, channelName: String?): Boolean =
        compiled.any { it.test(title) || (it.inChannel && channelName != null && it.test(channelName)) }
}

private fun containsWord(haystack: String, needle: String): Boolean {
    if (needle.isEmpty()) return false
    var from = 0
    while (true) {
        val at = haystack.indexOf(needle, from)
        if (at < 0) return false
        val before = if (at == 0) null else haystack[at - 1]
        val after = haystack.getOrNull(at + needle.length)
        // why: whole word means no letter or digit touches the match; a phrase ending in a symbol is bounded by what follows it all the same
        if ((before == null || !before.isLetterOrDigit() || !needle.first().isLetterOrDigit()) &&
            (after == null || !after.isLetterOrDigit() || !needle.last().isLetterOrDigit())
        ) {
            return true
        }
        from = at + 1
    }
}

// why: commonMain has no Unicode normalizer; this folds the Latin letters with diacritics to their base letter, one char to one char
private const val ACCENTED = "àáâãäåāăąçćĉċčďđèéêëēĕėęěĝğġģĥħìíîïĩīĭįıĵķĺļľŀłñńņňòóôõöøōŏőŕŗřśŝşšţťŧùúûüũūŭůűųŵýÿŷźżž"
private const val BASE = "aaaaaaaaacccccddeeeeeeeeegggghhiiiiiiiiijklllllnnnnoooooooooorrrsssstttuuuuuuuuuuwyyyzzz"

private fun fold(s: String): String = buildString(s.length) {
    for (c in s.lowercase()) {
        if (c in '̀'..'ͯ') continue
        val i = ACCENTED.indexOf(c)
        append(if (i >= 0) BASE[i] else c)
    }
}

/** Adds [word] (trimmed) unless the same entry is there; throws [IllegalArgumentException] when it does not [HiddenWord.validate]. */
public suspend fun Library.addHiddenWord(word: HiddenWord) {
    val w = word.copy(text = word.text.trim())
    w.validate()
    val now = prefValue(HiddenWordsPref)
    if (w !in now) set(HiddenWordsPref, now + w)
}

public suspend fun Library.removeHiddenWord(word: HiddenWord): Unit = set(HiddenWordsPref, prefValue(HiddenWordsPref) - word)

/** Hides [channel] from search, Explore and Up next; a subscription to it overrides this while it lasts. */
public suspend fun Library.hideChannel(channel: HiddenChannel) {
    val now = prefValue(HiddenChannelsPref)
    if (now.none { it.key == channel.key }) set(HiddenChannelsPref, now + channel)
}

public suspend fun Library.unhideChannel(key: SubKey): Unit = set(HiddenChannelsPref, prefValue(HiddenChannelsPref).filterNot { it.key == key })

/** Whether "Hide this channel" is offered: not subscribed (unsubscribing is the tool there) and not hidden already. */
public fun Library.canHideChannel(source: String, creatorId: String): Flow<Boolean> =
    combine(subscriptions.of(source, creatorId), pref(HiddenChannelsPref)) { sub, hidden -> sub == null && hidden.none { it.key == SubKey(source, creatorId) } }
        .distinctUntilChanged()
