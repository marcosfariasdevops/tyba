package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_connect
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_ads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_ads_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_chosen_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_device_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_unofficial
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_fact_unofficial_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_plain_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_code_expired
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_many
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_no_answer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_password
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_phone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_secret_store
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_storage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_wait
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_unsupported
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_unsupported_back
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Settings › Telegram: the person's API key, the sign-in and the connected account (docs/telegram.md). */
@Composable
fun TelegramScreen(onBack: () -> Unit, onChooseChannels: () -> Unit) {
    val viewModel: TelegramViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TelegramContentPage(state, viewModel.form, viewModel.events, onBack, onChooseChannels)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TelegramContentPage(state: TelegramUiState, form: TelegramForm, events: TelegramEvents, onBack: () -> Unit, onChooseChannels: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().testTag("telegram-page")) {
    val page = state.page
    val wide = paneSizeClass(maxWidth).atLeastExpanded
    val stepsBack = when (page) {
        is TelegramPage.Code, is TelegramPage.Password, TelegramPage.Unsupported -> true
        is TelegramPage.Key -> page.stored
        else -> false
    }
    BackHandler(stepsBack) { events.onStepBack() }
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(titleOf(page, wide)), onBack = if (stepsBack) events.onStepBack else onBack)
        LoadingBar(state.busy)
        when (page) {
            TelegramPage.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            TelegramPage.Unavailable -> EmptyState(Icons.AutoMirrored.Filled.Send, stringResource(Res.string.telegram_unavailable))
            TelegramPage.Unsupported -> EmptyState(Icons.AutoMirrored.Filled.Send, stringResource(Res.string.telegram_unsupported), actionLabel = stringResource(Res.string.telegram_unsupported_back), onAction = events.onStepBack)
            is TelegramPage.Key -> TelegramKeyPage(page, state, form, events, wide)
            is TelegramPage.Connect -> TelegramConnectPage(page, state, form, events, wide)
            is TelegramPage.Code -> TelegramCodePage(page.step, state, form, events, wide)
            is TelegramPage.Password -> TelegramPasswordPage(page.hint, state, form, events, wide)
            is TelegramPage.Account -> TelegramAccountPage(page, state, events, onChooseChannels)
        }
    }
}

private fun titleOf(page: TelegramPage, wide: Boolean): StringResource = when (page) {
    is TelegramPage.Key -> if (wide) Res.string.telegram_connect else Res.string.telegram_key_title
    is TelegramPage.Code -> if (wide) Res.string.telegram_connect else Res.string.telegram_code_title
    is TelegramPage.Password -> if (wide) Res.string.telegram_connect else Res.string.telegram_password_title
    is TelegramPage.Connect, TelegramPage.Unsupported -> Res.string.telegram_connect
    TelegramPage.Loading, TelegramPage.Unavailable, is TelegramPage.Account -> Res.string.telegram_title
}

/**
 * One step of the connection. When [wide], [aside] sits beside a card with the [fields] and the [actions]; else all in one column, with
 * the [actions] at its end and at the window's when there is room. It scrolls whole.
 */
@Composable
internal fun TelegramStepLayout(wide: Boolean, actions: @Composable ColumnScope.() -> Unit, aside: (@Composable ColumnScope.() -> Unit)? = null, fields: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val height = maxHeight
    val margin = LocalShell.current.window.windowMargin
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = margin), Alignment.TopCenter) {
        if (wide) {
            Row(Modifier.heightIn(min = height).padding(vertical = Spacing.xl), Arrangement.spacedBy(Spacing.xxl * 2), Alignment.CenterVertically) {
                if (aside != null) Column(Modifier.weight(1f, fill = false).widthIn(max = AsideWidth), Arrangement.spacedBy(Spacing.xl), content = aside)
                Surface(Modifier.width(CardWidth), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(CardInset), Arrangement.spacedBy(Spacing.xl)) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg), content = fields)
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = actions)
                    }
                }
            }
        } else {
            Column(Modifier.widthIn(max = CardWidth).heightIn(min = height).padding(vertical = Spacing.lg), Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
                    aside?.invoke(this)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg), content = fields)
                }
                Column(Modifier.padding(top = Spacing.xl), Arrangement.spacedBy(Spacing.sm), content = actions)
            }
        }
    }
}

private val AsideWidth = 440.dp
private val CardWidth = 448.dp
private val CardInset = 40.dp

/** The step's own title and text; on one column the app bar already says the [title]. */
@Composable
internal fun StepHeading(title: String, text: String, wide: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    if (wide) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** What a request came to and what the page has to warn about; nothing while there is neither. [shownElsewhere]: a field already says the refusal. */
@Composable
internal fun StepNotes(state: TelegramUiState, shownElsewhere: Boolean = false) {
    val refused = refusalText(state)
    if (refused != null && !shownElsewhere) StepNote(refused, MaterialTheme.colorScheme.error)
    if (state.plainText) StepNote(stringResource(Res.string.telegram_plain_text), MaterialTheme.colorScheme.error)
}

@Composable
internal fun StepNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = color)

/** What the last request was refused for, with the time left while Telegram takes no other. */
@Composable
internal fun refusalText(state: TelegramUiState): String? {
    val seconds = state.waitSeconds
    return if (seconds != null) stringResource(Res.string.telegram_refused_wait, duration(seconds)) else state.refusal?.let { stringResource(it.text) }
}

internal val TelegramRefusal.text: StringResource get() = when (this) {
    TelegramRefusal.Key -> Res.string.telegram_refused_key
    TelegramRefusal.PhoneNumber -> Res.string.telegram_refused_phone
    TelegramRefusal.Code -> Res.string.telegram_refused_code
    TelegramRefusal.CodeExpired -> Res.string.telegram_refused_code_expired
    TelegramRefusal.Password -> Res.string.telegram_refused_password
    is TelegramRefusal.TooMany -> Res.string.telegram_refused_many
    TelegramRefusal.Full -> Res.string.telegram_refused_full
    TelegramRefusal.Storage -> Res.string.telegram_refused_storage
    TelegramRefusal.NoAnswer -> Res.string.telegram_refused_no_answer
    TelegramRefusal.NoLibrary -> Res.string.telegram_refused_library
    TelegramRefusal.SecretStore -> Res.string.telegram_refused_secret_store
    TelegramRefusal.Channel, TelegramRefusal.Other -> Res.string.telegram_refused_other
}

/** What connecting an account means (ADR 0029). */
@Composable
internal fun TelegramFacts() = Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
    Fact(Icons.Default.Check, Res.string.telegram_fact_chosen, Res.string.telegram_fact_chosen_hint)
    Fact(Icons.Default.Lock, Res.string.telegram_fact_device, Res.string.telegram_fact_device_hint)
    Fact(Icons.Outlined.Shield, Res.string.telegram_fact_unofficial, Res.string.telegram_fact_unofficial_hint)
    Fact(Icons.Outlined.Info, Res.string.telegram_fact_ads, Res.string.telegram_fact_ads_hint)
}

@Composable
private fun Fact(icon: ImageVector, title: StringResource, hint: StringResource) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.lg)) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
    TitledText(title, hint)
}

@Composable
internal fun TitledText(title: StringResource, hint: StringResource) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
