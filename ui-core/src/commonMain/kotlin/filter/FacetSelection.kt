package io.gitlab.marcosfariasdev.tyba.sharedui.filter

/**
 * The facet picks that narrow one list, typed by [FacetKind]. Global policy (SFW and age limits, hidden words, hidden channels,
 * distractions and the languages policy) is never a facet here, and [clearAll] never touches it.
 */
public data class FacetSelection(
    public val included: Map<FacetKind, Set<FacetValue>> = emptyMap(),
    public val excluded: Map<FacetKind, Set<FacetValue>> = emptyMap(),
) {
    /**
     * This selection with [v] included: it leaves the excluded side, and when [caps] does not support multiple included values it
     * replaces the included values of [v]'s kind with just [v]. A kind that cannot include returns this selection unchanged.
     */
    public fun include(v: FacetValue, caps: FacetCapabilities): FacetSelection {
        if (!caps.include) return this
        val nextIncluded = if (caps.multiInclude) included.withValue(v) else included + (v.kind to setOf(v))
        return copy(included = nextIncluded, excluded = excluded.withoutValue(v))
    }

    /**
     * This selection with [v] excluded: it leaves the included side and joins the excluded values of its kind. A kind that cannot
     * exclude returns this selection unchanged.
     */
    public fun exclude(v: FacetValue, caps: FacetCapabilities): FacetSelection {
        if (!caps.exclude) return this
        return copy(included = included.withoutValue(v), excluded = excluded.withValue(v))
    }

    /** This selection without [v] on either side. */
    public fun clear(v: FacetValue): FacetSelection = copy(included = included.withoutValue(v), excluded = excluded.withoutValue(v))

    /** This selection without any included or excluded value of [kind]. */
    public fun clear(kind: FacetKind): FacetSelection = copy(included = included - kind, excluded = excluded - kind)

    /**
     * This selection with no facet values. Global policy (SFW and age limits, hidden words, hidden channels, distractions and the
     * languages policy) is never a facet here, so it is untouched.
     */
    public fun clearAll(): FacetSelection = FacetSelection()

    /**
     * Whether an item carrying [values] matches this selection: OR within the included values of one kind, AND across kinds, and
     * any excluded value present rejects (an exclusion wins over an inclusion). A kind with no included values does not constrain,
     * and a missing value matches a positive constraint only through the explicit [FacetValue] with [UNKNOWN_ID].
     */
    public fun matches(values: Map<FacetKind, Set<FacetValue>>): Boolean {
        for ((kind, excludedValues) in excluded) {
            if (excludedValues.isEmpty()) continue
            if (values.valuesOf(kind).any { it in excludedValues }) return false
        }
        for ((kind, includedValues) in included) {
            if (includedValues.isEmpty()) continue
            if (values.valuesOf(kind).none { it in includedValues }) return false
        }
        return true
    }

    /** The number of distinct included and excluded facet values; each value counts once. */
    public val activeCount: Int
        get() {
            val counted = HashSet<FacetValue>()
            included.values.forEach { counted.addAll(it) }
            excluded.values.forEach { counted.addAll(it) }
            return counted.size
        }
}

/**
 * The chips of this selection: included chips first, then excluded, each side by [FacetKind] order and values sorted by [label].
 * [label] supplies the visible text for each value; an excluded chip shows "Exclude: <label>" in the UI.
 */
public fun FacetSelection.summary(label: (FacetValue) -> String): List<FacetChip> = chips(included, Polarity.INCLUDE, label) + chips(excluded, Polarity.EXCLUDE, label)

private fun FacetSelection.chips(values: Map<FacetKind, Set<FacetValue>>, polarity: Polarity, label: (FacetValue) -> String): List<FacetChip> = FacetKind.entries.flatMap { kind ->
    values[kind].orEmpty()
        .map { FacetChip(it, polarity, label(it)) }
        .sortedBy { it.label }
}

private fun Map<FacetKind, Set<FacetValue>>.withValue(v: FacetValue): Map<FacetKind, Set<FacetValue>> {
    val current = this[v.kind].orEmpty()
    return if (v in current) this else this + (v.kind to current + v)
}

private fun Map<FacetKind, Set<FacetValue>>.withoutValue(v: FacetValue): Map<FacetKind, Set<FacetValue>> {
    val current = this[v.kind] ?: return this
    if (v !in current) return this
    val next = current - v
    return if (next.isEmpty()) this - v.kind else this + (v.kind to next)
}

private fun Map<FacetKind, Set<FacetValue>>.valuesOf(kind: FacetKind): Set<FacetValue> {
    val actual = this[kind]
    return if (actual.isNullOrEmpty()) setOf(FacetValue(kind, UNKNOWN_ID)) else actual
}
