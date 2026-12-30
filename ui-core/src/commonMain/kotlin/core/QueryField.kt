package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier

/**
 * Material's search field over a [query] its screen or ViewModel keeps. It asks to open or close the search with [onExpandedChange], and the
 * screen decides: a field that filters its own page has nothing to open.
 */
// why: the overload Material keeps opens the bar on every focus and has no field without a view, so this one has no replacement
@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@NonRestartableComposable
fun QueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) = SearchBarDefaults.InputField(
    query = query,
    onQueryChange = onQueryChange,
    onSearch = onSearch,
    expanded = expanded,
    onExpandedChange = onExpandedChange,
    modifier = modifier,
    placeholder = placeholder,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
)

/** [QueryField] whose text and cursor live in [state], for a search whose bar and open view are two fields over one text. */
// why: as above, the overload that stays opens the bar on every focus
@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@NonRestartableComposable
fun QueryField(
    state: TextFieldState,
    onSearch: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
) = SearchBarDefaults.InputField(
    state = state,
    onSearch = onSearch,
    expanded = expanded,
    onExpandedChange = onExpandedChange,
    modifier = modifier,
    placeholder = placeholder,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
    interactionSource = interactionSource,
)
