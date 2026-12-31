package io.gitlab.marcosfariasdev.tyba.sharedui.filter

/**
 * The kind of a facet value. Each kind is its own identity: the same [FacetValue.id] in two kinds never names the same choice, and a
 * source tag is not a personal work tag.
 */
public enum class FacetKind { MEDIA, GROUP, SOURCE, SOURCE_CATEGORY, SOURCE_TAG, WORK_TAG, LANGUAGE, FREQUENCY, STATUS, GENRE, SCORE, FINISHED_YEAR, ADDED_YEAR, ADDED_MONTH, CONFIDENCE }

/** Whether a facet choice keeps matching items or leaves them out. */
public enum class Polarity { INCLUDE, EXCLUDE }

/** The id of the explicit Unknown choice for a [FacetKind]; an item with no value for that kind matches a positive constraint only through it. */
public const val UNKNOWN_ID: String = "~unknown"

/**
 * One typed facet choice. [scope] holds the source id for source-specific categories and tags; a choice with no scope is global.
 * An explicit Unknown choice is `FacetValue(kind, UNKNOWN_ID)`.
 */
public data class FacetValue(val kind: FacetKind, val id: String, val scope: String? = null)

/**
 * What a surface's query supports for one [FacetKind]. A kind that cannot be included ignores [FacetSelection.include], one that cannot be
 * excluded ignores [FacetSelection.exclude], and one with [multiInclude] false keeps at most one included value (as a group does, while still
 * allowing several group exclusions).
 */
public data class FacetCapabilities(val include: Boolean = true, val exclude: Boolean = false, val multiInclude: Boolean = true)

/** One chip of a [FacetSelection.summary]. The UI renders an excluded chip with the text "No <label>", not colour or strike-through only. */
public data class FacetChip(val value: FacetValue, val polarity: Polarity, val label: String)
