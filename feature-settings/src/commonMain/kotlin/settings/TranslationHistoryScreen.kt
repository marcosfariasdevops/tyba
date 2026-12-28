package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_description_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_title_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_details
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_select
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLanguageName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_usage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Where the history leads: [onOpen] plays or reads a work, and [onSetting] opens Settings on one of its rows. */
class HistoryLinks(val onOpen: (PlayItem) -> Unit, val onSetting: (Setting) -> Unit)

/**
 * The history of translations by AI (docs/ui.md): the list with its search and filters, and beside it, once the page is expanded, a pane with the details of one entry
 * or the editor of the filters. Narrower, the details take the page's place and the editor is a sheet.
 */
@Composable
fun TranslationHistoryScreen(viewModel: TranslationHistoryViewModel, onBack: () -> Unit, links: HistoryLinks) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val events: TranslationHistoryEvents = viewModel
    val gate = LocalContentGate.current
    // why: held here, so the list keeps its place while the details take the page and when the window changes
    val listState = rememberLazyListState()
    var clearing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<TranslationHistory?>(null) }
    val opened = state.opened?.takeIf { gate.visibilityOf(it) != ContentVisibility.HIDE }
    val list: @Composable (Boolean) -> Unit = { wide ->
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(CoreRes.string.ai_history), onBack, container = MaterialTheme.colorScheme.surface) {
                HistoryMenu(links, canClear = state.page.total > 0) { clearing = true }
            }
            HistoryList(state, events, listState, wide) { links.onSetting(Setting.aiTitles) }
        }
    }
    val details: @Composable (TranslationHistory) -> Unit = { HistoryDetails(it, state, events, links) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        if (paneSizeClass(width).atLeastExpanded) {
            BackHandler(state.draft != null, events::closeFilters)
            HistoryPanes(width, filtering = state.draft != null, main = { list(true) }) {
                val draft = state.draft
                when {
                    draft != null -> HistoryFilterPane(draft, state, events)

                    opened != null -> Column(Modifier.fillMaxSize()) {
                        AppBar(stringResource(SettingsRes.string.ai_history_details), container = MaterialTheme.colorScheme.surface) {
                            DeleteAction { deleting = opened }
                            IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_close), { events.open(null) })
                        }
                        details(opened)
                    }

                    else -> Box(Modifier.fillMaxSize().padding(Spacing.xxl), Alignment.Center) {
                        Text(stringResource(SettingsRes.string.ai_history_select), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        } else {
            // why: the page of an entry that is not read yet is empty, so the list does not flash before the details a link leads to
            val onDetails = opened != null || (state.openedId != null && state.opened == null && !state.failed)
            BackHandler(onDetails) { events.open(null) }
            if (onDetails) {
                Column(Modifier.fillMaxSize()) {
                    AppBar(stringResource(SettingsRes.string.ai_history_details), { events.open(null) }, container = MaterialTheme.colorScheme.surface) { if (opened != null) DeleteAction { deleting = opened } }
                    if (opened != null) details(opened)
                }
            } else {
                list(false)
            }
            state.draft?.let { HistoryFilterSheet(it, state, events) }
        }
    }
    if (clearing) ClearDialog(state.page.total, events::clear) { clearing = false }
    deleting?.let { entry -> DeleteDialog(entry, { events.delete(entry.id) }) { deleting = null } }
}

/** Two cards on the chrome, as every page with a pane beside it; the pane of the filters is a tone higher, as the Feed's is. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun HistoryPanes(width: Dp, filtering: Boolean, main: @Composable () -> Unit, side: @Composable () -> Unit) {
    val card = MaterialTheme.shapes.large
    val colours = MaterialTheme.colorScheme
    SidePaneScaffold(
        calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = 2, horizontalPartitionSpacerSize = Spacing.sm),
        SidePaneBeside,
        "history",
        "history-side-pane",
        Modifier.background(colours.surfaceContainer),
        sideModifier = { Modifier.preferredWidth(SIDE_PANE) },
        main = { Surface(Modifier.fillMaxSize(), shape = card, color = colours.surface, content = main) },
        side = { Surface(Modifier.fillMaxSize(), shape = card, color = if (filtering) colours.surfaceContainerHigh else colours.surface, content = side) },
    )
}

@Composable
private fun HistoryMenu(links: HistoryLinks, canClear: Boolean, onClear: () -> Unit) = OverflowAction { close ->
    OverflowItem(stringResource(CoreRes.string.ai_what), Icons.Default.Tune) {
        close()
        links.onSetting(Setting.aiTitles)
    }
    OverflowItem(stringResource(CoreRes.string.ai_usage), Icons.Default.Speed) {
        close()
        links.onSetting(Setting.aiDailyLimit)
    }
    HorizontalDivider()
    val danger = MaterialTheme.colorScheme.error
    DropdownMenuItem(
        { Text(stringResource(SettingsRes.string.ai_history_clear)) },
        {
            close()
            onClear()
        },
        leadingIcon = { Icon(Icons.Default.Delete, null) },
        enabled = canClear,
        colors = MenuDefaults.itemColors(textColor = danger, leadingIconColor = danger),
    )
}

@Composable
private fun DeleteAction(onDelete: () -> Unit) = IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.ai_history_delete), onDelete)

@Composable
private fun ClearDialog(total: Int, onClear: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = stringResource(SettingsRes.string.ai_history_clear_confirm),
    text = pluralStringResource(SettingsRes.plurals.ai_history_clear_body, total, total),
    confirmLabel = stringResource(SettingsRes.string.ai_history_clear_all),
    onConfirm = onClear,
    onDismiss = onDismiss,
    destructive = true,
)

@Composable
private fun DeleteDialog(entry: TranslationHistory, onDelete: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = stringResource(SettingsRes.string.ai_history_delete_confirm),
    text = stringResource(if (entry.isTitle) SettingsRes.string.ai_history_delete_title_body else SettingsRes.string.ai_history_delete_description_body, sourceLanguageName(entry.sourceLanguage)),
    confirmLabel = stringResource(SettingsRes.string.ai_history_delete),
    onConfirm = onDelete,
    onDismiss = onDismiss,
    destructive = true,
)

internal val TranslationHistory.isTitle: Boolean get() = field == "title"

/** The name an entry goes by: the title it translated, else the one its work had. */
internal val TranslationHistory.shownTitle: String get() = if (isTitle) result else titleReference

internal fun ContentGate.visibilityOf(entry: TranslationHistory): ContentVisibility = visibility(entry.source, entry.contentRating, entry.creatorId, stored = true)

private val TranslationHistory.isSeries: Boolean get() = workKind == "series"

/** What opens the work of the entry, or null where the text was translated without knowing it. */
internal fun TranslationHistory.opener(nav: Navigator, onOpen: (PlayItem) -> Unit): (() -> Unit)? {
    if (isSeries) return { nav.openSeries(SeriesRoute(source, workId, titleReference, workCover)) }
    val type = workType ?: return null
    val url = workUrl ?: return null
    return { onOpen(PlayItem(source, workId, type, titleReference, url, creatorId, creatorName, workCover, entry = entry, contentRating = contentRating, origin = ItemOrigin.ROW)) }
}

/** [opener] in the page that shows the entry. */
@Composable
internal fun openerOf(entry: TranslationHistory, links: HistoryLinks): (() -> Unit)? = entry.opener(LocalShell.current.nav, links.onOpen)

private val SIDE_PANE = 344.dp
