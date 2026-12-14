package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.PageBack

/** A tile that opens a page: [icon], [title], [hint] and a chevron. */
@Composable
internal fun NavRow(title: String, hint: String?, icon: ImageVector, onClick: () -> Unit) = NavRow(title, hint, { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }, onClick)

/** A tile that opens a page, with [extra] before the chevron. */
@Composable
internal fun NavRow(title: String, hint: String?, leading: @Composable () -> Unit, onClick: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) = SettingRow(title, hint, onClick = onClick, leading = leading) {
    extra()
    // why: the whole tile opens the page; the chevron only says so
    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The tile of [setting] that opens its page, so a search hit on the setting lands on it. */
@Composable
internal fun NavRow(setting: Setting, hint: String?, icon: ImageVector, onClick: () -> Unit) = SettingRow(setting, hint, onClick = onClick, leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) {
    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A page inside a category (docs/ui.md): its back arrow and [title], then [content]; Back returns to the category's page. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler { onBack() }
    Column {
        PageBack(onBack, title)
        content()
    }
}

/** The filter field at the top of a long list on a [SubPage]. */
@Composable
internal fun ListFilterField(query: String, onQuery: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) = Box(modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md)) {
    OutlinedTextField(
        query,
        onQuery,
        Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        singleLine = true,
    )
}
