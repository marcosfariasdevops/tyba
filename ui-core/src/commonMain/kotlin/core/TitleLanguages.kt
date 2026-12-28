package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_unavailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/**
 * The languages of one page's title and description as its source has them (ADR 0026): the [current] one, null while nobody says which it is, the [original], the
 * [choices] whose text is known, all that the source offers on demand ([moreLanguages]), the loaded [text] and the pick.
 * [toSent] goes back to the source's own text, and is null unless nobody says which language that one is, so no line of a language leads to it.
 */
@Stable
class TitleLanguageUi(
    val key: TitleLanguageKey?,
    val current: String?,
    val original: String?,
    val choices: List<String>,
    val moreLanguages: List<String>,
    val loading: Boolean,
    val text: LocalizedText?,
    val onPick: (String) -> Unit,
    toSent: (() -> Unit)? = null,
) {
    private val offered: List<String> = moreLanguages.filter { tag -> choices.none { it.equals(tag, ignoreCase = true) } }

    /** Whether the list is too long for a menu, which then has only the languages at hand and leads to the picker. */
    val long: Boolean = choices.size + offered.size > MENU_LANGUAGES

    /** The languages a menu lists. */
    val listed: List<String> = if (long) choices + listOfNotNull(current).filter { choices.find(it) == null } else choices + offered

    /** The one of [listed] on screen. */
    val shown: String? = listed.find(current)

    /** The way back to the text of unnamed language, where there is another one to leave it for. */
    val sent: (() -> Unit)? = toSent?.takeIf { listed.isNotEmpty() }

    /** Whether there is another text than the one on screen. */
    val visible: Boolean = long || listed.any { it != shown } || (sent != null && current != null)
}

/** The most languages of a source that a menu lists itself. */
private const val MENU_LANGUAGES = 5

/** [language] as this list writes it: the same tag, or else the same primary subtag. */
internal fun List<String>.find(language: String?): String? = firstOrNull { it.equals(language, ignoreCase = true) } ?: firstOrNull { sameLanguage(it, language) }

/** The title language state and events a page reads (ADR 0026), over the session use case in the screen's scope. */
@Stable
class TitleLanguageActions(private val useCase: TitleLanguagesUseCase, private val scope: CoroutineScope) {
    fun state(key: TitleLanguageKey): StateFlow<TitleLanguageState> = useCase.state(key)

    fun choices(key: TitleLanguageKey, input: TitleLanguageInput, kept: List<String>): List<String> = useCase.choices(key, input, kept)

    val variantsVersion: StateFlow<Int> get() = useCase.variantsVersion

    suspend fun refresh(key: TitleLanguageKey, kept: List<String>) = useCase.refreshVariants(key, kept)

    fun select(key: TitleLanguageKey, language: String) {
        scope.launch { useCase.select(key, language) }
    }

    /** Drops the pick of [key], so its page shows the source's own text. */
    fun showSent(key: TitleLanguageKey) = useCase.pick(key, null)

    /** Loads [language] for [key] in the caller's coroutine, so it is cancelled when the page leaves the item. */
    suspend fun load(key: TitleLanguageKey, language: String) = useCase.select(key, language)

    fun failureShown(key: TitleLanguageKey) = useCase.clearFailure(key)
}

/** The session's title languages, provided by the app shell and test host so cards and menus use the same picks as detail pages. */
val LocalTitleLanguages = staticCompositionLocalOf<TitleLanguagesUseCase?> { null }

/**
 * The title and description language state of one item (ADR 0026): the use case holds the session's pick and loaded text per key, and
 * this only collects that state and sends pick events. The pick is keyed on [source] and [itemId].
 */
@Composable
fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    source: String,
    itemId: String,
    item: Item?,
    detail: Detail?,
    kept: List<String>,
): TitleLanguageUi {
    val input = remember(item, detail) { item?.titleLanguageInput(detail) }
    val key = remember(source, itemId) { titleLanguageKey(source, itemId) }
    return rememberTitleLanguage(actions, key, input, kept)
}

/** The title and description language state of one series header (ADR 0026), keyed apart from items with the same id. */
@Composable
fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    source: String,
    series: Series?,
    kept: List<String>,
): TitleLanguageUi {
    val key = remember(source, series) { series?.let { titleLanguageKey(source, it.id, TextVariantKind.SERIES) } }
    val input = remember(series) { series?.titleLanguageInput() }
    return rememberTitleLanguage(actions, key, input, kept)
}

@Composable
private fun rememberTitleLanguage(
    actions: TitleLanguageActions?,
    key: TitleLanguageKey?,
    input: TitleLanguageInput?,
    kept: List<String>,
): TitleLanguageUi {
    val notices = LocalNotices.current
    val stateFlow = remember(actions, key) {
        key?.let { actions?.state(it) } ?: flowOf(TitleLanguageState())
    }
    val state by stateFlow.collectAsStateWithLifecycle(TitleLanguageState())
    val version by remember(actions) { actions?.variantsVersion ?: flowOf(0) }.collectAsStateWithLifecycle(0)
    val choices = remember(actions, key, input, kept, version) {
        if (actions != null && key != null && input != null) actions.choices(key, input, kept) else emptyList()
    }
    // why: without a language for it, the text is the original only while the source gives no other original
    val sentLanguage = input?.run { textLanguage?.ifBlank { null } ?: originalLanguage?.takeIf { it.isNotBlank() && (originalTitle == null || originalTitle == title) } }
    val current = state.pick ?: sentLanguage

    LaunchedEffect(actions, key, input, kept) {
        if (actions != null && key != null && input != null) actions.refresh(key, kept)
    }
    // why: a card's Show original or Show translation sets the pick without its text, so the page loads it; the effect collects the state
    // rather than keying on it, since the load sets loading and a key on it would cancel the load it started
    LaunchedEffect(actions, key, input) {
        if (actions == null || key == null || input == null) return@LaunchedEffect
        actions.state(key).collect { s ->
            val pick = s.pick
            if (pick != null && !s.loading && !pick.equals(s.loadedLanguage, ignoreCase = true)) actions.load(key, pick)
        }
    }
    LaunchedEffect(actions, key, state.failure) {
        val failed = state.failure ?: return@LaunchedEffect
        notices.show(getString(CoreRes.string.title_language_unavailable, languageName(failed)))
        if (key != null) actions?.failureShown(key)
    }

    val choose: (String) -> Unit = { language ->
        if (actions != null && key != null && !language.equals(state.pick, ignoreCase = true)) actions.select(key, language)
    }
    val back: (() -> Unit)? = if (input == null || sentLanguage != null || actions == null || key == null) null else ({ actions.showSent(key) })
    return TitleLanguageUi(key, current, input?.originalLanguage?.ifBlank { null }, choices, input?.textLanguages.orEmpty(), state.loading, state.text, choose, back)
}

/** [rememberTitleLanguage] over a [use case][TitleLanguagesUseCase] in the caller's composition scope. */
@Composable
fun rememberTitleLanguage(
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
fun rememberTitleLanguage(
    useCase: TitleLanguagesUseCase?,
    source: String,
    series: Series?,
    kept: List<String>,
): TitleLanguageUi {
    val scope = rememberCoroutineScope()
    val actions = remember(useCase, scope) { useCase?.let { TitleLanguageActions(it, scope) } }
    return rememberTitleLanguage(actions, source, series, kept)
}
