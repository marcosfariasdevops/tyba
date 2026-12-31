package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.PublicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.members_only_player
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_age
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_age_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_bot
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_bot_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_details
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_disk
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_disk_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_hide_details
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_members
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_network
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_network_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_nobody
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_nobody_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_off_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_other
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_region
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_region_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_space
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_space_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_telegram_account
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_telegram_account_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_telegram_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_telegram_pause_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_unavailable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_error_unavailable_hint
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramGoneException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSignedOutException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDiskException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentNobodyException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSpaceException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOffException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsUnavailableException
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_unavailable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What kind of failure a playback error is, told by its cause or read from the source's message. */
enum class PlaybackProblem { AGE, BOT_CHECK, MEMBERS, REGION, UNAVAILABLE, NETWORK, NOBODY, SPACE, DISK, TORRENTS_OFF, TORRENTS_UNAVAILABLE, TELEGRAM_ACCOUNT, TELEGRAM_PAUSE, OTHER }

// why: sources only give a message; the first kind whose words appear wins, so "Sign in to confirm your age" reads as AGE and "Video unavailable. … in your country" as REGION
private val PROBLEM_WORDS = listOf(
    PlaybackProblem.AGE to listOf("confirm your age", "age-restricted", "age restricted", "inappropriate for some users"),
    PlaybackProblem.BOT_CHECK to listOf("not a bot", "sign in to confirm you", "captcha", "unusual traffic", "too many requests", "http 429", "status 429"),
    PlaybackProblem.MEMBERS to listOf("members-only", "members only", "join this channel"),
    PlaybackProblem.REGION to listOf("in your country", "in your region", "geo", "region", "country"),
    PlaybackProblem.UNAVAILABLE to listOf("private", "removed", "deleted", "terminated", "no longer available", "unavailable", "not found", "http 404", "status 404"),
    PlaybackProblem.NETWORK to listOf("timed out", "timeout", "unable to resolve", "unresolved", "connection refused", "connection reset", "no route to host", "network", "offline"),
)

/** The source's message without the script's stack lines or a leading "Error: ". */
fun errorDetails(error: String): String = error.lineSequence().filterNot { it.trimStart().startsWith("at ") }.joinToString("\n").trim().removePrefix("Error: ").trim()

/** The kind of a failure the app itself knows; null for one that only its message tells. */
fun playbackProblem(cause: Throwable?): PlaybackProblem? = when (cause) {
    is TorrentNobodyException -> PlaybackProblem.NOBODY

    is TorrentSpaceException -> PlaybackProblem.SPACE

    is TorrentDiskException -> PlaybackProblem.DISK

    is TorrentsOffException -> PlaybackProblem.TORRENTS_OFF

    is TorrentsUnavailableException -> PlaybackProblem.TORRENTS_UNAVAILABLE

    is TelegramGoneException -> PlaybackProblem.UNAVAILABLE

    is TelegramSignedOutException -> PlaybackProblem.TELEGRAM_ACCOUNT

    is TelegramException -> when (cause.refusal) {
        TelegramRefusal.Full -> PlaybackProblem.DISK
        TelegramRefusal.NoAnswer -> PlaybackProblem.NETWORK
        is TelegramRefusal.TooMany -> PlaybackProblem.TELEGRAM_PAUSE
        else -> null
    }

    else -> null
}

/** The kind of [error]; a members-only item that fails is [PlaybackProblem.MEMBERS] unless the message says something more specific. */
fun playbackProblem(error: String, membersOnly: Boolean = false): PlaybackProblem {
    val t = error.lowercase()
    val found = PROBLEM_WORDS.firstOrNull { (_, words) -> words.any { it in t } }?.first
    return if (membersOnly && (found == null || found == PlaybackProblem.UNAVAILABLE)) PlaybackProblem.MEMBERS else found ?: PlaybackProblem.OTHER
}

private class ProblemText(val icon: ImageVector, val title: StringResource, val hint: StringResource?)

private fun PlaybackProblem.text() = when (this) {
    PlaybackProblem.BOT_CHECK -> ProblemText(Icons.Default.VerifiedUser, PlayerRes.string.player_error_bot, PlayerRes.string.player_error_bot_hint)
    PlaybackProblem.AGE -> ProblemText(Icons.Default.Block, PlayerRes.string.player_error_age, PlayerRes.string.player_error_age_hint)
    PlaybackProblem.MEMBERS -> ProblemText(Icons.Default.Lock, PlayerRes.string.player_error_members, PlayerRes.string.members_only_player)
    PlaybackProblem.REGION -> ProblemText(Icons.Default.PublicOff, PlayerRes.string.player_error_region, PlayerRes.string.player_error_region_hint)
    PlaybackProblem.UNAVAILABLE -> ProblemText(Icons.Default.VideocamOff, PlayerRes.string.player_error_unavailable, PlayerRes.string.player_error_unavailable_hint)
    PlaybackProblem.NETWORK -> ProblemText(Icons.Default.CloudOff, PlayerRes.string.player_error_network, PlayerRes.string.player_error_network_hint)
    PlaybackProblem.NOBODY -> ProblemText(Icons.Default.PersonOff, PlayerRes.string.player_error_nobody, PlayerRes.string.player_error_nobody_hint)
    PlaybackProblem.SPACE -> ProblemText(Icons.Default.Storage, PlayerRes.string.player_error_space, PlayerRes.string.player_error_space_hint)
    PlaybackProblem.DISK -> ProblemText(Icons.Default.Storage, PlayerRes.string.player_error_disk, PlayerRes.string.player_error_disk_hint)
    PlaybackProblem.TORRENTS_OFF -> ProblemText(Icons.Default.PowerSettingsNew, PlayerRes.string.player_error_off, PlayerRes.string.player_error_off_hint)
    PlaybackProblem.TORRENTS_UNAVAILABLE -> ProblemText(Icons.Default.Block, CoreRes.string.torrents_unavailable, null)
    PlaybackProblem.TELEGRAM_ACCOUNT -> ProblemText(Icons.Default.CloudOff, PlayerRes.string.player_error_telegram_account, PlayerRes.string.player_error_telegram_account_hint)
    PlaybackProblem.TELEGRAM_PAUSE -> ProblemText(Icons.Default.CloudOff, PlayerRes.string.player_error_telegram_pause, PlayerRes.string.player_error_telegram_pause_hint)
    PlaybackProblem.OTHER -> ProblemText(Icons.Default.ErrorOutline, PlayerRes.string.player_error_other, null)
}

/**
 * The failure of the playing item, in [ink] over the black video area or on the audio page: what kind it is, what to do, the source's own message under Details,
 * and retry and open-in-browser. A short area (a phone's inline player) keeps the title and the buttons only.
 */
@Composable
fun PlaybackError(error: String, membersOnly: Boolean, url: String, onRetry: () -> Unit, modifier: Modifier = Modifier, ink: Color = Color.White, cause: Throwable? = null) {
    val problem = playbackProblem(cause) ?: playbackProblem(error, membersOnly)
    val text = problem.text()
    var details by remember(error) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    BoxWithConstraints(modifier.testTag("playback-error"), contentAlignment = Alignment.Center) {
        val roomy = maxHeight >= 300.dp
        Column(
            Modifier.widthIn(max = 520.dp).padding(horizontal = if (roomy) Spacing.lg else Spacing.md, vertical = if (roomy) 56.dp else 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (roomy) Icon(text.icon, null, Modifier.size(40.dp), tint = ink)
            if (roomy || !details) {
                Text(
                    stringResource(text.title),
                    Modifier.semantics { heading() },
                    style = if (roomy) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = ink,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val body = if (details || text.hint == null) errorDetails(error) else stringResource(text.hint)
            // why: this title says all there is, and the message only says it again
            if (problem != PlaybackProblem.TORRENTS_UNAVAILABLE && (roomy || details)) {
                SelectionContainer {
                    Text(
                        body,
                        style = if (details) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = ink.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        maxLines = if (roomy) 6 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Button(onRetry) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(ButtonDefaults.IconSize))
                    Text(stringResource(PlayerRes.string.player_retry), Modifier.padding(start = ButtonDefaults.IconSpacing))
                }
                if (isWebUrl(url)) {
                    OutlinedButton({ uri.openWeb(url) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(ButtonDefaults.IconSize), tint = ink)
                        Text(stringResource(CoreRes.string.feed_open_in_browser), Modifier.padding(start = ButtonDefaults.IconSpacing), color = ink)
                    }
                }
                if (text.hint != null) {
                    val label = stringResource(if (details) PlayerRes.string.player_error_hide_details else PlayerRes.string.player_error_details)
                    // why: a phone's inline player has no width for a third labelled button
                    if (roomy) {
                        TextButton({ details = !details }) { Text(label, color = ink.copy(alpha = 0.8f)) }
                    } else {
                        Tip(label) { IconButton({ details = !details }) { Icon(if (details) Icons.Default.Info else Icons.Outlined.Info, label, tint = ink) } }
                    }
                }
            }
        }
    }
}
