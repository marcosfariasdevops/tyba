package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetSelectionOf
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.slug
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toLines
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_media
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_by_rules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_matches
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_pick_by_hand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_rule_any
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_rule_tags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_rules_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_create
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The facets a new list by rules can ask for, in the order of their fields. */
private val newListFacets = listOf(FacetKind.MEDIA, FacetKind.STATUS, FacetKind.GENRE, FacetKind.SCORE, FacetKind.FINISHED_YEAR, FacetKind.WORK_TAG)

/** How many of the works that match have their cover under the rules. */
private const val MATCH_COVERS = 5

private val MatchCoverWidth = 48.dp

private val PicksSaver = listSaver<FacetSelection, String>({ it.toLines() }) { facetSelectionOf(it) }

/**
 * Names a new list and says what fills it (docs/ui.md): the user, or the rules picked here over the works of [collection], whose matches it counts and shows.
 * [onCreate] takes the name and the rules, null for a list made by hand.
 */
@Composable
internal fun NewListDialog(collection: TrackingUiState, onCreate: (String, FacetSelection?) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var byRules by rememberSaveable { mutableStateOf(false) }
    var picks by rememberSaveable(stateSaver = PicksSaver) { mutableStateOf(FacetSelection()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.lists_new)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.lists_name)) }, singleLine = true)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!byRules, { byRules = false }, SegmentedButtonDefaults.itemShape(0, 2), Modifier.testTag("new-list-hand")) { Text(stringResource(Res.string.lists_pick_by_hand), maxLines = 1) }
                    SegmentedButton(byRules, { byRules = true }, SegmentedButtonDefaults.itemShape(1, 2), Modifier.testTag("new-list-rules")) { Text(stringResource(Res.string.lists_by_rules), maxLines = 1) }
                }
                if (byRules) Rules(collection, picks) { picks = it }
            }
        },
        confirmButton = {
            // why: a list with no rule would be All works under another name
            ConfirmButton(stringResource(CoreRes.string.playlists_create), Icons.Default.Add, {
                onDismiss()
                onCreate(name.trim(), picks.takeIf { byRules })
            }, enabled = name.isNotBlank() && (!byRules || picks.activeCount > 0))
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** A field per facet with what the works offer for it, over the works that fit all the [picks]. */
@Composable
private fun Rules(collection: TrackingUiState, picks: FacetSelection, onPick: (FacetSelection) -> Unit) {
    val gate = LocalContentGate.current
    val works = remember(collection, gate) { collection.shown(gate).rows.orEmpty() }
    val offers = remember(works, picks, collection.facts) { collectionOffers(CollectionList(), works, listOf(picks), collection.facts) }
    val matches = remember(works, picks, collection.facts) { works.collection(CollectionFilter(facets = picks, facts = collection.facts)) }
    CollectionHeading(stringResource(Res.string.lists_rules_match))
    // why: half of a phone's dialog is too narrow for what a field holds
    newListFacets.chunked(if (LocalShell.current.rail) 2 else 1).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            row.forEach { kind -> RuleField(kind, offers[kind].orEmpty(), picks, collection, onPick, Modifier.weight(1f)) }
        }
    }
    if (picks.activeCount == 0) return
    CollectionHeading(pluralStringResource(Res.plurals.lists_matches, matches.size, matches.size))
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        matches.take(MATCH_COVERS).forEach { work ->
            WorkPoster(work, collection.covers[work.source to work.seriesId], collection.visibility(gate, work) == ContentVisibility.BLUR, Modifier.width(MatchCoverWidth), MaterialTheme.shapes.small)
        }
    }
}

/** The values [picks] include of [kind] as an exposed dropdown of what is offered: several of them, or one score, since a higher one is within a lower one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleField(kind: FacetKind, offered: List<FacetValue>, picks: FacetSelection, collection: TrackingUiState, onPick: (FacetSelection) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val picked = picks.included[kind].orEmpty()
    val any = stringResource(Res.string.lists_rule_any)
    val names = offered.associateWith { it.name(null, collection.installed) }
    ExposedDropdownMenuBox(open, { open = it && offered.isNotEmpty() }, modifier) {
        OutlinedTextField(
            offered.filter { it in picked }.joinToString { names.getValue(it) }.ifEmpty { any },
            {},
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, offered.isNotEmpty()).testTag("rule-${kind.name}"),
            enabled = offered.isNotEmpty(),
            readOnly = true,
            singleLine = true,
            label = {
                val title = when (kind) {
                    FacetKind.MEDIA -> stringResource(Res.string.library_media)
                    FacetKind.WORK_TAG -> stringResource(Res.string.lists_rule_tags)
                    else -> facetTitle(kind)
                }
                Text(title, maxLines = 1)
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
        )
        ExposedDropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(any) }, {
                onPick(picks.clear(kind))
                open = false
            }, trailingIcon = { if (picked.isEmpty()) Icon(Icons.Default.Check, null) })
            offered.forEach { value ->
                val on = value in picked
                DropdownMenuItem({ Text(names.getValue(value)) }, {
                    val rest = if (kind == FacetKind.SCORE) picks.clear(kind) else picks
                    onPick(if (on) picks.clear(value) else rest.include(value, collectionFacets))
                    open = false
                }, Modifier.testTag("rule-${value.slug}"), trailingIcon = { if (on) Icon(Icons.Default.Check, null) })
            }
        }
    }
}
