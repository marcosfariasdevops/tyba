@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_ahead
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_from
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_nobody
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_running
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_unread
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_with
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AiSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DeviceNeeds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalMetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.failureText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageNameInText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import org.jetbrains.compose.resources.stringResource

/** The dialog that says who translates subtitles and when, drawn by the app frame since it is one of Settings'; null where nobody drew one. */
val LocalSubtitleTranslator = staticCompositionLocalOf<(@Composable (onDismiss: () -> Unit) -> Unit)?> { null }

private const val MINUTE_MILLIS = 60_000L

/** The subtitles that AI makes, among the ones of what plays: whose they are, what they are made from and how far they are. A tap uses them, and tries again what failed. */
@Composable
internal fun AiSubtitleRow(ai: AiSubtitles, onPick: (from: String?) -> Unit) {
    val languages = LocalMetadataTranslator.current?.languages
    var asking by remember(ai.from, ai.target) { mutableStateOf(false) }
    val failed = ai.status == FieldStatus.FAILED
    Box(Modifier.padding(bottom = Spacing.md)) {
        SegmentedListItem(
            selected = ai.selected,
            onClick = {
                if (ai.need != null && languages != null) {
                    asking = true
                } else if (failed || !ai.selected) {
                    onPick(null)
                }
            },
            shapes = rowShapes(0, 1),
            modifier = Modifier.fillMaxWidth().testTag("ai-subtitles"),
            leadingContent = { Box(Modifier.width(FlagWidth), Alignment.Center) { LanguageFlag(ai.target, height = 18.dp) } },
            trailingContent = when {
                failed -> ({ Icon(Icons.Default.Refresh, stringResource(CoreRes.string.error_try_again)) })
                ai.selected -> ({ Icon(Icons.Default.Check, null) })
                else -> null
            },
            supportingContent = { Text(aiNote(ai), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
            colors = rowColors(),
        ) { Text(languageName(ai.target)) }
    }
    if (asking && languages != null) {
        DeviceNeeds(ai.from.takeIf { ai.need == DeviceNeed.FILES }, ai.target, languages, { asking = false }) { from ->
            asking = false
            onPick(from)
        }
    }
}

/** What the row of [ai] says under the language: why it failed, else who translates, from what, and how far it is. */
@Composable
private fun aiNote(ai: AiSubtitles): String {
    val translator = LocalMetadataTranslator.current
    if (ai.status == FieldStatus.FAILED) {
        val reason = ai.failure
        return if (reason == null || translator == null) stringResource(PlayerRes.string.player_ai_unread) else failureText(reason, listOf(TranslatedField.SUBTITLE), translator)
    }
    val who = translatorName(ai.providerId, ai.providerName)
    val made = if (ai.from == UNKNOWN_LANGUAGE) who else stringResource(PlayerRes.string.player_ai_from, who, languageNameInText(ai.from))
    if (ai.status != FieldStatus.RUNNING) return made
    val minutes = (ai.aheadMillis ?: 0) / MINUTE_MILLIS
    val far = if (minutes > 0) stringResource(PlayerRes.string.player_ai_ahead, minutes) else stringResource(PlayerRes.string.player_ai_running)
    return "$made · $far"
}

/** Who translates subtitles, which opens [LocalSubtitleTranslator] to change it. */
@Composable
internal fun TranslateWithRow(ai: AiSubtitles) {
    // why: without one that can be asked for anything there is nobody to choose, and Settings is where the first is added
    val choice = LocalSubtitleTranslator.current?.takeIf { LocalMetadataTranslator.current != null } ?: return
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(bottom = Spacing.md)) {
        SegmentedListItem(
            { open = true },
            rowShapes(0, 1),
            Modifier.fillMaxWidth().testTag("ai-subtitles-with"),
            leadingContent = { Box(Modifier.width(FlagWidth), Alignment.Center) { Icon(Icons.Default.Translate, null) } },
            trailingContent = { Icon(Icons.Default.ChevronRight, null) },
            supportingContent = { Text(if (ai.providerId == null) stringResource(PlayerRes.string.player_ai_nobody) else translatorName(ai.providerId, ai.providerName)) },
            colors = rowColors(),
        ) { Text(stringResource(PlayerRes.string.player_ai_with)) }
    }
    if (open) choice { open = false }
}
