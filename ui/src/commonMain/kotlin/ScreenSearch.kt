package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** A screen's own search: its [query], and on a narrow bar whether the field has taken the bar's place ([open]). */
@Stable
internal class BarSearch(query: String = "", open: Boolean = false) {
    var query by mutableStateOf(query)
    var open by mutableStateOf(open)

    fun close() { query = ""; open = false }

    /** The [SearchSpec] for this search, under [hint]; [trailing] sits in the field before its clear button. */
    fun spec(hint: String, trailing: (@Composable () -> Unit)? = null, fieldModifier: Modifier = Modifier) =
        SearchSpec(hint, query, { query = it }, open, { open = true }, ::close, trailing = trailing, fieldModifier = fieldModifier)

    companion object {
        val Saver = listSaver<BarSearch, Any>(save = { listOf(it.query, it.open) }, restore = { BarSearch(it[0] as String, it[1] as Boolean) })
    }
}

@Composable
internal fun rememberBarSearch(): BarSearch = rememberSaveable(saver = BarSearch.Saver) { BarSearch() }

/**
 * What an [AppBar] needs for its search field. [onClose] ends the search (the back arrow of the narrow bar and Escape in the field).
 * Browse has its own Material search bar ([BrowseSearchBar]).
 */
internal class SearchSpec(
    val hint: String,
    val query: String,
    val onQuery: (String) -> Unit,
    val open: Boolean,
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
    val trailing: (@Composable () -> Unit)? = null,
    val fieldModifier: Modifier = Modifier,
)

/** The search field of every screen: a pill like the desktop header's. [autoFocus] focuses it and opens the keyboard once. */
@Composable
internal fun SearchPill(spec: SearchSpec, modifier: Modifier = Modifier, height: Dp = Sizes.searchPill, autoFocus: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    BasicTextField(
        spec.query, spec.onQuery,
        modifier.height(height).then(spec.fieldModifier).semantics { contentDescription = spec.hint }.focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) { spec.onClose(); focusManager.clearFocus() }
                escape
            },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxSize().background(c.surfaceContainerHigh, CircleShape).padding(start = Spacing.lg, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = c.onSurfaceVariant)
                Spacer(Modifier.width(Spacing.md))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (spec.query.isEmpty()) Text(spec.hint, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    field()
                }
                spec.trailing?.invoke()
                if (spec.query.isNotEmpty()) IconAction(Icons.Default.Clear, stringResource(Res.string.search_clear), { spec.onQuery("") }, tint = c.onSurfaceVariant)
            }
        },
    )
}

/** A narrow bar while its search is open: back, then the field, at the bar's own height so the list below stays put. */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun OpenSearchBar(spec: SearchSpec) {
    BackHandler { spec.onClose() }
    // why: a search opened with a query already in it (Browse showing results) should not pop the keyboard over them
    val focusNow = remember { spec.query.isEmpty() }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .height(Sizes.appBar).padding(start = Spacing.xs, end = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.search_close), spec.onClose)
        SearchPill(spec, Modifier.weight(1f), autoFocus = focusNow)
    }
}
