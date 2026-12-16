package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_change
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_unavailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What the title language chip and its owner show (ADR 0026): the current language, the choices, the loaded text and the actions. */
@Stable
internal class TitleLanguageUi(
    val current: String?,
    val choices: List<String>,
    val moreLanguages: List<String>,
    val loading: Boolean,
    val text: LocalizedText?,
    val visible: Boolean,
    val onCycle: () -> Unit,
    val onPick: (String) -> Unit,
)

/** The title language state and events a chip reads (ADR 0026), over the session use case in the screen's scope. */
@Stable
internal class TitleLanguageActions(private val useCase: TitleLanguagesUseCase, private val scope: CoroutineScope) {
    fun state(key: String): StateFlow<TitleLanguageState> = useCase.state(key)

    fun choices(source: String, item: Item, detail: Detail?, kept: List<String>): List<String> = useCase.choices(source, item, detail, kept)

    fun choices(source: String, series: Series, kept: List<String>): List<String> = useCase.choices(source, series, kept)

    internal fun choices(source: String, itemId: String, input: TitleLanguageInput, kept: List<String>): List<String> = useCase.choices(source, itemId, input, kept)

    val variantsVersion: StateFlow<Int> get() = useCase.variantsVersion

    suspend fun refresh(source: String, itemId: String, kept: List<String>) = useCase.refreshVariants(source, itemId, kept)

    fun select(key: String, language: String) {
        scope.launch { useCase.select(key, language) }
    }

    /** Loads [language] for [key] in the caller's coroutine, so it is cancelled when the page leaves the item. */
    suspend fun load(key: String, language: String) = useCase.select(key, language)

    fun failureShown(key: String) = useCase.clearFailure(key)
}

/** The session's title languages, provided by the app shell and test host so cards and menus use the same picks as detail pages. */
internal val LocalTitleLanguages = staticCompositionLocalOf<TitleLanguagesUseCase?> { null }

/** A card's title with its session-picked variant, or [title] when the item has no pick. */
@Composable
internal fun rememberCardTitle(item: PlayItem, title: String): String {
    val titles = LocalTitleLanguages.current
    val key = titleLanguageKey(item.source, item.itemId)
    val picked by remember(titles, key) { titles?.pickedTitle(key) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    return picked ?: title
}

/**
 * The title and description language state of one item (ADR 0026): the use case holds the session's pick and loaded text per key, and
 * this only collects that state and sends pick events. The pick is keyed on [source] and [itemId].
 */
@Composable
internal fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    source: String,
    itemId: String,
    item: Item?,
    detail: Detail?,
    kept: List<String>,
): TitleLanguageUi {
    val input = remember(item, detail) { item?.titleLanguageInput(detail) }
    return rememberTitleLanguage(actions, source, itemId, input, kept)
}

/** The title and description language state of one series header (ADR 0026), keyed apart from items with the same id. */
@Composable
internal fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    source: String,
    series: Series?,
    kept: List<String>,
): TitleLanguageUi {
    val itemId = remember(series) { series?.let { seriesTitleLanguageId(it.id) } }
    val input = remember(series) { series?.titleLanguageInput() }
    return rememberTitleLanguage(actions, source, itemId, input, kept)
}

@Composable
private fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    source: String,
    itemId: String?,
    input: TitleLanguageInput?,
    kept: List<String>,
): TitleLanguageUi {
    val notices = LocalNotices.current
    val itemKey = itemId?.let { titleLanguageKey(source, it) }
    val stateFlow = remember(actions, itemKey) {
        itemKey?.let { actions?.state(it) } ?: flowOf(TitleLanguageState())
    }
    val state by stateFlow.collectAsStateWithLifecycle(TitleLanguageState())
    val version by remember(actions) { actions?.variantsVersion ?: flowOf(0) }.collectAsStateWithLifecycle(0)
    val choices = remember(actions, source, itemId, input, kept, version) {
        if (actions != null && itemId != null && input != null) actions.choices(source, itemId, input, kept) else emptyList()
    }
    val baseLanguage = remember(input, choices) {
        input?.textLanguage?.takeIf { it.isNotBlank() }
            ?: choices.firstOrNull()
            ?: input?.originalLanguage?.takeIf { it.isNotBlank() }
            ?: input?.textLanguages?.firstOrNull()
    }
    val current = state.pick ?: baseLanguage

    LaunchedEffect(actions, source, itemId, input, kept) {
        if (actions != null && itemId != null && input != null) actions.refresh(source, itemId, kept)
    }
    // why: a card's Show original or Show translation sets the pick without its text, so the page loads it; the effect collects the state
    // rather than keying on it, since the load sets loading and a key on it would cancel the load it started
    LaunchedEffect(actions, itemKey, input) {
        if (actions == null || itemKey == null || input == null) return@LaunchedEffect
        actions.state(itemKey).collect { s ->
            val pick = s.pick
            if (pick != null && !s.loading && !pick.equals(s.loadedLanguage, ignoreCase = true)) actions.load(itemKey, pick)
        }
    }
    LaunchedEffect(actions, itemKey, state.failure) {
        val failed = state.failure ?: return@LaunchedEffect
        notices.show(getString(Res.string.title_language_unavailable, languageName(failed)))
        if (itemKey != null) actions?.failureShown(itemKey)
    }

    val choose: (String) -> Unit = { language ->
        if (actions != null && itemKey != null && !language.equals(state.pick, ignoreCase = true)) actions.select(itemKey, language)
    }
    val cycle: () -> Unit = {
        if (current != null && choices.isNotEmpty()) {
            val index = choices.indexOfFirst { sameLanguage(it, current) }
            val next = if (index < 0) choices.first() else choices[(index + 1) % choices.size]
            choose(next)
        }
    }
    val more = input?.textLanguages.orEmpty()
    val visible = current != null && (choices.size >= 2 || more.isNotEmpty())
    return TitleLanguageUi(current, choices, more, state.loading, state.text, visible, cycle, choose)
}

/** [rememberTitleLanguage] over a [use case][TitleLanguagesUseCase] in the caller's composition scope. */
@Composable
internal fun rememberTitleLanguage(
    useCase: TitleLanguagesUseCase?,
    source: String,
    itemId: String,
    item: Item?,
    detail: Detail?,
    kept: List<String>,
): TitleLanguageUi {
    val scope = rememberCoroutineScope()
    val actions = remember(useCase, scope) { useCase?.let { TitleLanguageActions(it, scope) } }
    return rememberTitleLanguage(actions, source, itemId, item, detail, kept)
}

/** [rememberTitleLanguage] for a series header over a [use case][TitleLanguagesUseCase] in the caller's composition scope. */
@Composable
internal fun rememberTitleLanguage(
    useCase: TitleLanguagesUseCase?,
    source: String,
    series: Series?,
    kept: List<String>,
): TitleLanguageUi {
    val scope = rememberCoroutineScope()
    val actions = remember(useCase, scope) { useCase?.let { TitleLanguageActions(it, scope) } }
    return rememberTitleLanguage(actions, source, series, kept)
}

/** The chip's More languages picker open state, so a page can open it from its overflow where the bar lacks room for the button. */
@Stable
internal class TitleLanguageChipState {
    var pickerOpen by mutableStateOf(false)
}

/** A remembered [TitleLanguageChipState]. */
@Composable
internal fun rememberTitleLanguageChipState(): TitleLanguageChipState = remember { TitleLanguageChipState() }

/**
 * The detail page's title language chip: flag and primary subtag cycling on tap, with a separate More languages button beside it that
 * opens the language picker with [TitleLanguageUi.moreLanguages] when [showMoreButton] is true; [state] can open the same picker from
 * an overflow menu instead.
 */
@Composable
internal fun TitleLanguageChip(
    ui: TitleLanguageUi,
    modifier: Modifier = Modifier,
    state: TitleLanguageChipState = rememberTitleLanguageChipState(),
    showMoreButton: Boolean = true,
) {
    val current = ui.current ?: return
    if (!ui.visible) return
    val description = stringResource(Res.string.title_language_change, languageName(current))
    val moreLabel = stringResource(Res.string.title_language_more)
    val code = primaryLanguageTag(current).uppercase()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AssistChip(
            onClick = ui.onCycle,
            label = { Text(code) },
            leadingIcon = {
                if (ui.loading) {
                    CircularProgressIndicator(Modifier.size(AssistChipDefaults.IconSize).testTag("title-language-loading"), strokeWidth = 2.dp)
                } else {
                    // why: the flag sizes by aspect ratio, which in the chip's icon slot took the whole row; 18 by 12 is its 3:2 at 12dp
                    LanguageFlag(current, Modifier.width(18.dp), height = 12.dp)
                }
            },
            modifier = Modifier.testTag("title-language-chip").semantics { contentDescription = description },
        )
        if (showMoreButton && ui.moreLanguages.isNotEmpty()) {
            IconButton(
                onClick = { state.pickerOpen = true },
                modifier = Modifier.size(48.dp).testTag("title-language-menu").semantics { contentDescription = moreLabel },
            ) {
                Icon(Icons.Default.Translate, null)
            }
        }
    }
    if (state.pickerOpen) {
        LanguagePicker(
            title = moreLabel,
            languages = ui.moreLanguages,
            selected = current,
            onDismiss = { state.pickerOpen = false },
        ) { language ->
            state.pickerOpen = false
            ui.onPick(language)
        }
    }
}
