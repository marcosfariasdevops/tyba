package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.UserRegex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.regexProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.userRegexOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group

/** What a group rule can look at (docs/library.md). */
public enum class RuleField {
    /** The subscription's name; a media link's name is never matched (ADR 0006). */
    NAME,
    DESCRIPTION,

    /** The source's tags for the channel. */
    TAGS,

    /** The source categories of the channel's known items. */
    CATEGORIES,
}

/** What a rule matches one subscription against; [names] holds its own name. */
public class ChannelFacts(
    public val names: List<String>,
    public val description: String? = null,
    public val tags: List<String> = emptyList(),
    public val categories: Collection<String> = emptyList(),
) {
    internal fun of(field: RuleField): Collection<String> = when (field) {
        RuleField.NAME -> names
        RuleField.DESCRIPTION -> listOfNotNull(description)
        RuleField.TAGS -> tags
        RuleField.CATEGORIES -> categories
    }
}

/**
 * A group's rule over the checked [fields] (docs/library.md): [text] is comma-separated terms, a field matching when it contains any of them,
 * or with [regex] one regular expression found anywhere in a field. Both ignore case; an invalid regex matches nothing.
 */
public data class GroupRule(val fields: Set<RuleField>, val text: String, val regex: Boolean = false) {
    private val terms: Set<String> = if (regex) emptySet() else nameTermsOf(text)
    private val pattern: UserRegex? = if (regex && text.isNotBlank()) userRegexOrNull(text) else null

    /** Whether the rule can match anything: a field checked and some text. */
    public val isActive: Boolean get() = fields.isNotEmpty() && (if (regex) text.isNotBlank() else terms.isNotEmpty())

    /** The reason [text] is not a valid regex, for the editor; null when it is, or when [regex] is off. */
    public val error: String? get() = if (regex && text.isNotBlank()) regexError(text) else null

    public fun matches(facts: ChannelFacts): Boolean = isActive && fields.any { f -> facts.of(f).any(::matchesText) }

    private fun matchesText(value: String): Boolean = if (regex) pattern?.foundIn(value) == true else terms.any { value.contains(it, ignoreCase = true) }
}

private fun regexError(text: String): String? = regexProblem(text)

/** Splits what the user typed into rule terms: separated by commas, trimmed, blanks and repeats in any case dropped. */
public fun nameTermsOf(text: String): Set<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toSet()

/** The group's rule, or null when it has none (all channels, nothing checked or no text). */
public val Group.rule: GroupRule? get() = if (allChannels) null else GroupRule(ruleFields, ruleText, ruleRegex).takeIf { it.isActive }

/** Writes [rule] into the group's columns; terms are stored tidied, a regex as typed. */
public fun Group.withRule(rule: GroupRule?): Group = when {
    rule == null -> copy(ruleFields = emptySet(), ruleText = "", ruleRegex = false)
    rule.regex -> copy(ruleFields = rule.fields, ruleText = rule.text, ruleRegex = true)
    else -> copy(ruleFields = rule.fields, ruleText = nameTermsOf(rule.text).joinToString(", "), ruleRegex = false)
}
