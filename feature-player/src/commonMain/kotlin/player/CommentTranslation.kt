@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_show_translation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.originalAudioOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.spokenLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DeviceNeeds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalMetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.failureText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberAiField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_translate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_original
import org.jetbrains.compose.resources.stringResource

/**
 * What the comments of [item] are translated by (docs/library.md). No source says what language a comment is in, so it is taken to be the one of the [item]'s own text
 * ([language]), or the one the person [named] when this device asked them, which then goes for the other comments too.
 */
@Stable
class CommentLanguage(val item: PlayItem, private val language: String?) {
    var named: String? by mutableStateOf(null)

    val assumed: String? get() = named ?: language
}

/** The [CommentLanguage] of the comments of [item], whose own text is in [language] where its source says it. */
@Composable
fun rememberCommentLanguage(item: PlayItem, language: String?): CommentLanguage = remember(item.source, item.itemId, language) { CommentLanguage(item, language) }

/** [rememberCommentLanguage] of what plays, by the rating of its page too. */
@Composable
internal fun rememberCommentLanguage(n: NowPlaying): CommentLanguage {
    // why: a source that does not say what its text is written in may still say what is spoken
    val language = n.detail?.item?.textLanguage ?: n.streams?.let { spokenLanguage(it, originalAudioOf(it)) }
    return rememberCommentLanguage(remember(n.item, n.detail) { n.rated() }, language)
}

/** [c] as AI may translate it, or null while it cannot be, which is also what the content gate covers. */
@Composable
internal fun rememberCommentField(c: Comment, about: CommentLanguage): AiField? {
    val item = about.item
    val key = remember(item.source, item.itemId, c.id) { FieldKey(item.source, item.itemId, TextVariantKind.ITEM, TranslatedField.COMMENT, c.id) }
    val assumed = about.assumed
    val text = remember(c.text, item, assumed) { FieldText(c.text, null, title = item.title, work = item.workInfo(), assumed = assumed).takeIf { it.text.any(Char::isLetter) } }
    return rememberAiField(key.takeIf { rememberVisibility(item) == ContentVisibility.SHOW }, text, sourceName = "")
}

/** Whether AI wrote what [AiField.shown] shows; a text in the person's own language comes back as it was. */
private val AiField.changed: Boolean get() = state.entry?.let { it.result != it.sourceText.trim() } == true

/** The one control of a comment's language, under its text: to translate it, to stop that, and to go between the translation and the original (docs/ui.md). */
@Composable
internal fun CommentTranslation(field: AiField, about: CommentLanguage) {
    val translator = LocalMetadataTranslator.current ?: return
    var asking by remember(field.key) { mutableStateOf(false) }

    fun translate(from: String? = null) = translator.translate(field.key, field.title, field.work, from)
    val state = field.state
    when (state.status) {
        FieldStatus.OFF -> return

        FieldStatus.RUNNING -> CommentAction(stringResource(CoreRes.string.ai_text_cancel), busy = true) { translator.cancel(field.key) }

        FieldStatus.DONE -> if (field.changed) {
            CommentAction(stringResource(if (state.original) PlayerRes.string.comments_show_translation else CoreRes.string.title_language_show_original)) { translator.showOriginal(field.key, !state.original) }
        }

        FieldStatus.OFFERED, FieldStatus.FAILED -> {
            val failure = state.failure
            if (failure != null) Text(failureText(failure, listOf(TranslatedField.COMMENT), translator), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            CommentAction(stringResource(if (failure == null) CoreRes.string.ai_text_translate else CoreRes.string.error_try_again)) { if (state.need == null) translate() else asking = true }
        }
    }
    if (asking) {
        DeviceNeeds(state.language, state.target, translator.languages, { asking = false }) { from ->
            asking = false
            translate(from)
            if (from != null) about.named = from
        }
    }
}

@Composable
private fun CommentAction(label: String, busy: Boolean = false, onClick: () -> Unit) = TextButton(
    onClick,
    Modifier.testTag("comment-translate").semantics { liveRegion = LiveRegionMode.Polite },
    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.ExtraSmallContainerHeight, hasStartIcon = true),
) {
    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val icon = Modifier.size(ButtonDefaults.ExtraSmallIconSize)
        if (busy) CircularProgressIndicator(icon, strokeWidth = 2.dp) else Icon(Icons.Default.Translate, null, icon)
        Spacer(Modifier.width(ButtonDefaults.ExtraSmallIconSpacing))
        Text(label)
    }
}
