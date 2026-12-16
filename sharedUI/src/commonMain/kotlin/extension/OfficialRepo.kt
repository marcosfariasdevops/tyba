package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_official_repo_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_official_repo_name
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import org.jetbrains.compose.resources.stringResource

/** ADR 0004: the official repo shows by name; any other repo by its URL. */
@Composable
internal fun repoTitle(url: String): String = if (url == OFFICIAL_REPO_URL) stringResource(Res.string.ext_official_repo_name) else url

/** The row that re-adds the official repo after the user removed it. */
@Composable
internal fun OfficialRepoOffer(busy: Boolean, onAdd: () -> Unit) {
    val name = stringResource(Res.string.ext_official_repo_name)
    val hint = stringResource(Res.string.ext_official_repo_hint)
    SettingRow(name, hint) {
        FilledTonalButton(onAdd, Modifier.testTag("official-repo-add"), enabled = !busy) { Text(stringResource(Res.string.ext_add_repo)) }
    }
}
