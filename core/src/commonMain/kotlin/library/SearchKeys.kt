package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

public const val SEARCH_TRIGGER_SETTING: String = "search.trigger"
public const val SEARCH_KEY_PREFIX: String = "search.key." // + source key (e.g. "yt.ext" or "x#live")
public val SEARCH_TRIGGERS: List<String> = listOf("!", ":", "%")
public const val DEFAULT_SEARCH_TRIGGER: String = "!"

public fun Library.searchTrigger(): Flow<String> =
    db.settings().observe(SEARCH_TRIGGER_SETTING).map { v -> v?.takeIf { it in SEARCH_TRIGGERS } ?: DEFAULT_SEARCH_TRIGGER }

public suspend fun Library.setSearchTrigger(t: String) {
    require(t in SEARCH_TRIGGERS) { "unknown search trigger: $t" }
    if (t == DEFAULT_SEARCH_TRIGGER) db.settings().delete(SEARCH_TRIGGER_SETTING) else db.settings().put(Setting(SEARCH_TRIGGER_SETTING, t))
}

public fun Library.searchKeyOverrides(): Flow<Map<String, String>> =
    db.settings().observePrefix(SEARCH_KEY_PREFIX).map { rows ->
        rows.filter { it.key.startsWith(SEARCH_KEY_PREFIX) }.associate { it.key.removePrefix(SEARCH_KEY_PREFIX) to it.value }
    }

public suspend fun Library.setSearchKey(source: String, key: String?) {
    val k = key?.let(::normalizeSearchKey).orEmpty()
    if (k.isEmpty()) db.settings().delete(SEARCH_KEY_PREFIX + source) else db.settings().put(Setting(SEARCH_KEY_PREFIX + source, k))
}

public fun normalizeSearchKey(raw: String): String =
    raw.lowercase().filter { !it.isWhitespace() && it.toString() !in SEARCH_TRIGGERS }

private val BUILT_IN_KEYS = mapOf("youtube" to "yt", "twitch" to "tw")

/** [names]: source key -> display name, in source order. Overrides win; the rest get a default no other source uses. */
public fun searchKeys(names: Map<String, String>, overrides: Map<String, String>): Map<String, String> {
    val slugs = names.mapValues { (_, n) -> n.lowercase().filter { it.isLetterOrDigit() } }
    val out = LinkedHashMap<String, String>()
    val taken = HashSet<String>(overrides.values)
    for ((source, slug) in slugs) {
        val key = overrides[source] ?: run {
            val others = slugs.filterKeys { it != source }.values
            val k = BUILT_IN_KEYS[slug]?.takeIf { it !in taken }
                ?: (2..slug.length).map { slug.take(it) }.firstOrNull { p -> p !in taken && others.none { it.startsWith(p) } }
                ?: slug.takeIf { it !in taken }
                ?: generateSequence(1) { it + 1 }.map { slug + it }.first { it !in taken }
            taken += k
            k
        }
        out[source] = key
    }
    return out
}

/** "<trigger><key> rest" -> (source key, "rest"); null when the text does not start that way or no source has that key. */
public fun parseSearchKey(text: String, trigger: String, keys: Map<String, String>): Pair<String, String>? {
    if (!text.startsWith(trigger)) return null
    val space = text.indexOf(' ')
    if (space < 0) return null
    val key = text.substring(trigger.length, space)
    val source = keys.entries.firstOrNull { it.value.equals(key, ignoreCase = true) }?.key ?: return null
    return source to text.substring(space + 1)
}
