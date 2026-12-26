package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.looksLikeSetupError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorDetailsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_notices_collapse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_notices_expand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_load_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_needs_setup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_setup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_need_setup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_details
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val JS_ERROR_PREFIX = Regex("^(?:[A-Z][A-Za-z]*)?Error:\\s*")

/**
 * Turns a raw extension error string into a concise, user-readable message by dropping JS stack frames (`at ...`),
 * leading `Error:` / `TypeError:` prefixes, and any redundant leading source-name prefix.
 */
internal fun cleanErrorMessage(raw: String, sourceName: String? = null): String {
    val withoutStack = raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("at ") }
        .joinToString("\n")
        .trim()
    if (withoutStack.isEmpty()) return errorSummary(raw)
    var text = withoutStack.replaceFirst(JS_ERROR_PREFIX, "").trimStart()
    val prefixes = buildList {
        val trimmed = sourceName?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            add(trimmed)
            val firstWord = trimmed.substringBefore(' ')
            if (firstWord != trimmed && firstWord.length >= 2) add(firstWord)
        }
    }
    val stripped = prefixes.firstNotNullOfOrNull { prefix ->
        val match = Regex("^${Regex.escape(prefix)}:\\s*", RegexOption.IGNORE_CASE).find(text)
        match?.let { text.substring(it.range.last + 1).trimStart() }
    }
    if (!stripped.isNullOrEmpty()) {
        text = stripped.replaceFirstChar { it.uppercase() }
    }
    return text.ifEmpty { errorSummary(raw) }
}

/** Navigates directly to the Settings › Sources & extensions page for the extension owning [sourceKey]. */
internal fun openExtensionSettings(shell: Shell, sourceKey: String) {
    requestedExtensionPage.value = parseSourceKey(sourceKey).first
    shell.nav.openSettings(SettingsCategory.SOURCES)
}

/** One source's load failure or setup requirement for display in Browse notices. */
internal class BrowseIssue(
    val sourceKey: String,
    val name: String,
    val icon: ByteArray?,
    val rawError: String,
    val needsSetup: Boolean,
    val errorCause: Throwable? = null,
) {
    val recoveryCause: Throwable? get() = errorCause?.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }
}

/**
 * Renders unconfigured sources ("Needs setup") and load failures ("Could not load") as compact Material 3 cards.
 * Multiple items in either group collapse into a single summary card by default unless [expandedByDefault] is true.
 */
@Composable
internal fun BrowseSourceNotices(
    issues: List<BrowseIssue>,
    onOpenSettings: (String) -> Unit,
    onRetry: ((String) -> Unit)? = null,
    expandedByDefault: Boolean = false,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
) {
    if (issues.isEmpty()) return
    val (setup, errors) = issues.partition { it.needsSetup && it.recoveryCause == null }
    var detailsFor by remember { mutableStateOf<BrowseIssue?>(null) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (setup.isNotEmpty()) SetupNoticesCard(setup, onOpenSettings, expandedByDefault)
        if (errors.isNotEmpty()) ErrorNoticesCard(errors, onRetry, { detailsFor = it }, expandedByDefault, extensions, device)
    }
    detailsFor?.let { issue ->
        ErrorDetailsDialog(issue.rawError, "browse-error") { detailsFor = null }
    }
}

@Composable
private fun SetupNoticesCard(setup: List<BrowseIssue>, onOpenSettings: (String) -> Unit, expandedByDefault: Boolean) {
    Surface(
        Modifier.fillMaxWidth().testTag("browse-setup-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        if (setup.size == 1) {
            val issue = setup.single()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                ExtensionIcon(issue.name, issue.icon, 32.dp)
                Column(Modifier.weight(1f)) {
                    Text(issue.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        cleanErrorMessage(issue.rawError, issue.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton({ onOpenSettings(issue.sourceKey) }, Modifier.testTag("browse-setup-action-${issue.sourceKey}")) {
                    Text(stringResource(Res.string.browse_source_setup))
                }
            }
        } else {
            var expanded by rememberSaveable { mutableStateOf(expandedByDefault) }
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth()
                        .testTag("browse-setup-header")
                        .clickable(
                            onClickLabel = stringResource(if (expanded) Res.string.browse_notices_collapse else Res.string.browse_notices_expand),
                            role = Role.Button,
                        ) { expanded = !expanded }
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(Icons.Default.Tune, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(
                            pluralStringResource(Res.plurals.browse_sources_need_setup, setup.size, setup.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            setup.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (expanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    setup.forEach { issue ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            ExtensionIcon(issue.name, issue.icon, 28.dp)
                            Column(Modifier.weight(1f)) {
                                Text(issue.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    cleanErrorMessage(issue.rawError, issue.name),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton({ onOpenSettings(issue.sourceKey) }, Modifier.testTag("browse-setup-action-${issue.sourceKey}")) {
                                Text(stringResource(Res.string.browse_source_setup))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorNoticesCard(
    errors: List<BrowseIssue>,
    onRetry: ((String) -> Unit)?,
    onDetails: (BrowseIssue) -> Unit,
    expandedByDefault: Boolean,
    extensions: ExtensionRepository?,
    device: DeviceState?,
) {
    Surface(
        Modifier.fillMaxWidth().testTag("browse-error-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        if (errors.size == 1) {
            val issue = errors.single()
            val cause = issue.recoveryCause
            Column(Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.xs)) {
                Row(
                    Modifier.fillMaxWidth().padding(end = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    ExtensionIcon(issue.name, issue.icon, 28.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.browse_source_load_failed, issue.name),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (cause == null || extensions == null || device == null) {
                            Text(
                                cleanErrorMessage(issue.rawError, issue.name),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (cause != null && extensions != null && device != null) {
                    SourceRecovery(cause, { onRetry?.invoke(issue.sourceKey) }, extensions, device)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({ onDetails(issue) }, Modifier.testTag("browse-error-details-${issue.sourceKey}")) {
                            Text(stringResource(CoreRes.string.error_details), color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        if (onRetry != null) {
                            TextButton({ onRetry(issue.sourceKey) }, Modifier.testTag("browse-error-retry-${issue.sourceKey}")) {
                                Text(stringResource(CoreRes.string.error_try_again), color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        } else {
            var expanded by rememberSaveable { mutableStateOf(expandedByDefault) }
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth()
                        .testTag("browse-error-header")
                        .clickable(
                            onClickLabel = stringResource(if (expanded) Res.string.browse_notices_collapse else Res.string.browse_notices_expand),
                            role = Role.Button,
                        ) { expanded = !expanded }
                        .padding(start = Spacing.md, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Column(Modifier.weight(1f)) {
                        Text(
                            pluralStringResource(Res.plurals.browse_sources_failed, errors.size, errors.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            errors.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onRetry != null) {
                        TextButton({ errors.forEach { onRetry(it.sourceKey) } }, Modifier.testTag("browse-error-retry-all")) {
                            Text(stringResource(CoreRes.string.error_try_again), color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                }
                if (expanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.2f))
                    errors.forEach { issue ->
                        val cause = issue.recoveryCause
                        Column(Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.sm, top = Spacing.xs)) {
                            Row(
                                Modifier.fillMaxWidth().padding(end = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                ExtensionIcon(issue.name, issue.icon, 28.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        issue.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (cause == null || extensions == null || device == null) {
                                        Text(
                                            cleanErrorMessage(issue.rawError, issue.name),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (cause != null && extensions != null && device != null) {
                                SourceRecovery(cause, { onRetry?.invoke(issue.sourceKey) }, extensions, device)
                            } else {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton({ onDetails(issue) }, Modifier.testTag("browse-error-details-${issue.sourceKey}")) {
                                        Text(stringResource(CoreRes.string.error_details), color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    if (onRetry != null) {
                                        TextButton({ onRetry(issue.sourceKey) }, Modifier.testTag("browse-error-retry-${issue.sourceKey}")) {
                                            Text(stringResource(CoreRes.string.error_try_again), color = MaterialTheme.colorScheme.onErrorContainer)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Compact inline card for a single shelf, source page, section page, or search failure. */
@Composable
internal fun BrowseInlineError(
    rawError: String,
    sourceName: String? = null,
    needsSetup: Boolean = looksLikeSetupError(rawError),
    onOpenSettings: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    tag: String = "browse-inline-error",
    errorCause: Throwable? = null,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
) {
    val cause = errorCause?.takeIf { diagnoseSourceError(it) != SourceErrorKind.OTHER }
    if (cause != null && extensions != null && device != null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm).testTag(tag)) {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(Spacing.sm)) {
                    sourceName?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    SourceRecovery(cause, { onRetry?.invoke() }, extensions, device)
                }
            }
        }
        return
    }
    val message = cleanErrorMessage(rawError, sourceName)
    var details by remember(rawError) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm)) {
        if (needsSetup && onOpenSettings != null) {
            Surface(Modifier.fillMaxWidth().testTag(tag), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(Icons.Default.Tune, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(
                            sourceName ?: stringResource(Res.string.browse_source_needs_setup),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(onOpenSettings, Modifier.testTag("$tag-setup")) {
                        Text(stringResource(Res.string.browse_source_setup))
                    }
                }
            }
        } else {
            Surface(Modifier.fillMaxWidth().testTag(tag), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
                Column(Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.xs)) {
                    Row(
                        Modifier.fillMaxWidth().padding(end = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (sourceName != null) stringResource(Res.string.browse_source_load_failed, sourceName) else stringResource(Res.string.browse_source_unavailable),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({ details = true }, Modifier.testTag("$tag-details")) {
                            Text(stringResource(CoreRes.string.error_details), color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        if (onRetry != null) {
                            TextButton(onRetry, Modifier.testTag("$tag-retry")) {
                                Text(stringResource(CoreRes.string.error_try_again), color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }
    }
    if (details) {
        ErrorDetailsDialog(rawError, tag) { details = false }
    }
}
