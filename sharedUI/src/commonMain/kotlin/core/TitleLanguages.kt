package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_change
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.title_language_unavailable
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What the title language chip and its owner show (ADR 0025): the current language, the choices, the loaded text and the actions. */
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

/** The session's title languages, provided by the app shell and test host so cards and menus use the same picks as detail pages. */
internal val LocalTitleLanguages = staticCompositionLocalOf<TitleLanguagesUseCase?> { null }

private class LoadedText(val language: String, val text: LocalizedText)

/** A card's title with its session-picked variant, or [title] when the item has no pick. */
@Composable
internal fun rememberCardTitle(item: PlayItem, title: String): String {
    val titles = LocalTitleLanguages.current
    val key = titleLanguageKey(item.source, item.itemId)
    val picked by remember(titles, key) { titles?.pickedTitle(key) ?: flowOf<String?>(null) }.collectAsState(null)
    return picked ?: title
}

/**
 * The title and description language state of one item (ADR 0025): [useCase] holds the session's pick, and this loads the picked
 * variant's text, keeping the old text while it loads or when the language has none. The pick is keyed on [source] and [itemId].
 */
@Composable
internal fun rememberTitleLanguage(
    useCase: TitleLanguagesUseCase?,
    source: String,
    itemId: String,
    item: Item?,
    detail: Detail?,
    kept: List<String>,
): TitleLanguageUi {
    val notices = LocalNotices.current
    val itemKey = "$source\u0000$itemId"
    val pickedFlow = remember(useCase, itemKey) { useCase?.picked(itemKey) ?: flowOf<String?>(null) }
    val picked by pickedFlow.collectAsState(null)
    val version by remember(useCase) { useCase?.variantsVersion ?: flowOf(0) }.collectAsState(0)
    val choices = remember(useCase, item, detail, kept, version) {
        if (useCase != null && item != null) useCase.choices(item, detail, kept) else emptyList()
    }
    val baseLanguage = remember(item, detail, choices) {
        item?.textLanguage?.takeIf { it.isNotBlank() }
            ?: choices.firstOrNull()
            ?: item?.originalLanguage?.takeIf { it.isNotBlank() }
            ?: detail?.textLanguages?.firstOrNull()
    }
    val current = picked ?: baseLanguage
    var loading by remember(useCase, itemKey) { mutableStateOf(false) }
    var loaded by remember(useCase, itemKey) { mutableStateOf<LoadedText?>(null) }
    var fallback by remember(useCase, itemKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(useCase, source, itemId, item, kept) {
        if (useCase != null && item != null) useCase.refreshVariants(source, itemId, kept)
    }
    LaunchedEffect(useCase, itemKey, item, picked) {
        val target = picked
        val engine = useCase
        val currentItem = item
        if (engine == null || currentItem == null || target == null) {
            loading = false
            if (target == null) loaded = null
            return@LaunchedEffect
        }
        if (loaded?.language?.equals(target, ignoreCase = true) == true) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val result = try {
            engine.text(source, itemId, target)
        } finally {
            loading = false
        }
        if (result != null) {
            loaded = LoadedText(target, result)
            fallback = target
        } else {
            notices.show(getString(Res.string.title_language_unavailable, languageName(target)))
            val back = fallback?.takeIf { !it.equals(target, ignoreCase = true) }
            engine.pick(itemKey, back)
        }
    }

    val choose: (String) -> Unit = { language ->
        if (useCase != null && !language.equals(picked, ignoreCase = true)) {
            fallback = picked
            useCase.pick(itemKey, language)
        }
    }
    val cycle: () -> Unit = {
        val now = current
        if (now != null && choices.isNotEmpty()) {
            val index = choices.indexOfFirst { sameLanguage(it, now) }
            val next = if (index < 0) choices.first() else choices[(index + 1) % choices.size]
            choose(next)
        }
    }
    val more = detail?.textLanguages.orEmpty()
    val visible = current != null && (choices.size >= 2 || more.isNotEmpty())
    return TitleLanguageUi(current, choices, more, loading, loaded?.text, visible, cycle, choose)
}

/** The detail page's title language chip: flag and primary subtag, cycling on tap, with a menu to pick any language the source offers. */
@Composable
internal fun TitleLanguageChip(ui: TitleLanguageUi, modifier: Modifier = Modifier) {
    val current = ui.current ?: return
    if (!ui.visible) return
    val description = stringResource(Res.string.title_language_change, languageName(current))
    val moreLabel = stringResource(Res.string.title_language_more)
    val code = primaryLanguageTag(current).uppercase()
    var menu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    Box(modifier) {
        AssistChip(
            onClick = ui.onCycle,
            label = { Text(code) },
            leadingIcon = {
                if (ui.loading) {
                    CircularProgressIndicator(Modifier.size(AssistChipDefaults.IconSize).testTag("title-language-loading"), strokeWidth = 2.dp)
                } else {
                    LanguageFlag(current, height = 12.dp)
                }
            },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(AssistChipDefaults.IconSize)) },
            modifier = Modifier.testTag("title-language-chip").semantics { contentDescription = description },
        )
        Box(
            Modifier.align(Alignment.CenterEnd).size(32.dp).testTag("title-language-menu")
                .clickable(role = Role.Button, onClickLabel = moreLabel) { menu = true }
                .semantics { contentDescription = moreLabel },
        )
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                text = { Text(moreLabel) },
                onClick = {
                    menu = false
                    picker = true
                },
                leadingIcon = { Icon(Icons.Default.Translate, null) },
            )
        }
    }
    if (picker) {
        LanguagePicker(
            title = moreLabel,
            languages = ui.moreLanguages,
            selected = current,
            onDismiss = { picker = false },
        ) { language ->
            picker = false
            ui.onPick(language)
        }
    }
}
