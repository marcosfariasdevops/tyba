package io.gitlab.marcosfariasdev.tyba.sharedui.filter

/** This selection as lines of text, for a saved state that holds no other types; [facetSelectionOf] reads them back. */
fun FacetSelection.toLines(): List<String> = included.lines(INCLUDED) + excluded.lines(EXCLUDED)

/** The selection [lines] hold; a line that names no known kind, as an older version may have left one, is skipped. */
fun facetSelectionOf(lines: List<String>): FacetSelection {
    val included = mutableMapOf<FacetKind, MutableSet<FacetValue>>()
    val excluded = mutableMapOf<FacetKind, MutableSet<FacetValue>>()
    for (line in lines) {
        val parts = line.split('|')
        if (parts.size < 4) continue
        val kind = FacetKind.entries.firstOrNull { it.name == parts[1] } ?: continue
        val value = FacetValue(kind, parts[2].unescaped(), parts[3].unescaped().ifEmpty { null })
        val side = if (parts[0] == INCLUDED) included else excluded
        side.getOrPut(kind) { mutableSetOf() }.add(value)
    }
    return FacetSelection(included, excluded)
}

private const val INCLUDED = "I"
private const val EXCLUDED = "E"

private fun Map<FacetKind, Set<FacetValue>>.lines(side: String): List<String> = flatMap { (kind, values) -> values.map { "$side|${kind.name}|${it.id.escaped()}|${it.scope.orEmpty().escaped()}" } }

private fun String.escaped(): String = replace("%", "%25").replace("|", "%7C")

private fun String.unescaped(): String = replace("%7C", "|").replace("%25", "%")
