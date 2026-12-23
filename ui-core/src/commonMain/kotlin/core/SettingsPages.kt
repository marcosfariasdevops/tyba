package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier

/** A tile that opens a page: [title], [hint] and a chevron. */
@Composable
fun NavRow(title: String, hint: String?, onClick: () -> Unit) = SettingRow(title, hint, onClick = onClick) { OpensIcon() }

/** A tile that opens the page of a thing, whose image is [leading], with [extra] before the chevron. */
@Composable
fun NavRow(title: String, hint: String?, leading: @Composable () -> Unit, onClick: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) = SettingRow(title, hint, onClick = onClick, leading = leading) {
    extra()
    OpensIcon()
}

/** The tile of [setting] that opens its page, so a search hit on the setting lands on it. */
@Composable
fun NavRow(setting: Setting, hint: String?, onClick: () -> Unit) = SettingRow(setting, hint, onClick = onClick) { OpensIcon() }

/** A page inside a category (docs/ui.md): its back arrow and [title], then [content]; Back returns to the category's page. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler { onBack() }
    Column {
        PageBack(onBack, title)
        content()
    }
}

/** The filter field at the top of a long list on a [SubPage]. */
@Composable
fun ListFilterField(query: String, onQuery: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) = Box(modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.md)) {
    OutlinedTextField(
        query,
        onQuery,
        Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        singleLine = true,
    )
}
