package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionChallengeException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_account
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_account_action
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_allowlist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_browser_error
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_not_chosen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_not_chosen_action
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_proxy_auth
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_rate_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_sign_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_sign_in_action
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_tunnel_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_verify
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_verify_action
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_webview_unavailable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun Throwable.challengeOrNull(): ExtensionChallengeException? {
    var current: Throwable? = this
    repeat(16) {
        val t = current ?: return null
        if (t is ExtensionChallengeException) return t
        val next = t.cause
        if (next === t) return null
        current = next
    }
    return null
}

private fun diagnosticFor(kind: SourceErrorKind): StringResource = when (kind) {
    SourceErrorKind.ACCOUNT -> CoreRes.string.source_recovery_account
    SourceErrorKind.NOT_CHOSEN -> CoreRes.string.source_recovery_not_chosen
    SourceErrorKind.VERIFY -> CoreRes.string.source_recovery_verify
    SourceErrorKind.SIGN_IN -> CoreRes.string.source_recovery_sign_in
    SourceErrorKind.ALLOWLIST -> CoreRes.string.source_recovery_allowlist
    SourceErrorKind.RATE_LIMIT -> CoreRes.string.source_recovery_rate_limit
    SourceErrorKind.TUNNEL_DOWN -> CoreRes.string.source_recovery_tunnel_down
    SourceErrorKind.PROXY_AUTH -> CoreRes.string.source_recovery_proxy_auth
    SourceErrorKind.WEBVIEW_UNAVAILABLE -> CoreRes.string.source_recovery_webview_unavailable
    SourceErrorKind.OTHER -> CoreRes.string.source_recovery_other
}

/** Says which set-up this device lacks ([SourceErrorKind.isSetUp]), with the way to its page. */
@Composable
public fun SetUpNotice(kind: SourceErrorKind, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val shell = LocalShell.current
    Text(stringResource(diagnosticFor(kind)), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    when (kind) {
        SourceErrorKind.ACCOUNT -> FilledTonalButton(onClick = { shell.nav.openTelegram() }) { Text(stringResource(CoreRes.string.source_recovery_account_action)) }
        SourceErrorKind.NOT_CHOSEN -> FilledTonalButton(onClick = { shell.nav.openTelegramChannels() }) { Text(stringResource(CoreRes.string.source_recovery_not_chosen_action)) }
        else -> Unit
    }
}

/**
 * One source failure with its localized diagnostic and Material action. A browser challenge or sign-in wall opens the extension's
 * allowlisted interactive WebView and retries the source once when the session completes without cancellation; a set-up this device lacks
 * is a [SetUpNotice]; other failures offer Try again.
 */
@Composable
public fun SourceRecovery(
    error: Throwable,
    retry: () -> Unit,
    extensions: ExtensionRepository,
    device: DeviceState,
    modifier: Modifier = Modifier,
) {
    val kind = remember(error) { diagnoseSourceError(error) }
    if (kind.isSetUp) {
        SetUpNotice(kind, modifier.padding(Spacing.gutter))
        return
    }
    val challenge = remember(error) { error.challengeOrNull() }
    val installed by remember(extensions) { extensions.installed() }.collectAsStateWithLifecycle(emptyList())
    val extension = challenge?.let { c -> installed.firstOrNull { it.id == c.extensionId } }
    val supportsWebView = remember(extension?.manifest) { extension?.manifestOrNull()?.capabilities?.contains(Capability.WEBVIEW) == true }
    val backendAvailable = device.webView?.available == true
    val retryNow by rememberUpdatedState(retry)
    var opening by remember(error) { mutableStateOf(false) }
    var openFailed by remember(error) { mutableStateOf(false) }
    var request by remember(error) { mutableIntStateOf(0) }
    val isBrowserAction = kind == SourceErrorKind.VERIFY || kind == SourceErrorKind.SIGN_IN
    val browserAction = isBrowserAction && challenge != null && supportsWebView
    val diagnostic = when {
        browserAction && !backendAvailable -> CoreRes.string.source_recovery_webview_unavailable
        browserAction && openFailed -> CoreRes.string.source_recovery_browser_error
        else -> diagnosticFor(kind)
    }
    LaunchedEffect(error, request) {
        if (request == 0) return@LaunchedEffect
        val current = challenge ?: return@LaunchedEffect
        try {
            val snapshot = runCatchingExceptions {
                extensions.openInteractiveWebView(current.extensionId, current.url, current.kind)
            }.onFailure {
                // why: an open failure leaves the diagnostic in place and enables the action again; it never retries on its own
                openFailed = true
            }.getOrNull()
            currentCoroutineContext().ensureActive()
            if (snapshot != null && !snapshot.cancelled) retryNow()
        } finally {
            opening = false
        }
    }
    Column(
        modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(Spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(stringResource(diagnostic), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        if (browserAction) {
            FilledTonalButton(
                onClick = {
                    if (!opening) {
                        openFailed = false
                        opening = true
                        request += 1
                    }
                },
                enabled = backendAvailable && !opening,
            ) {
                Text(stringResource(if (kind == SourceErrorKind.VERIFY) CoreRes.string.source_recovery_verify_action else CoreRes.string.source_recovery_sign_in_action))
            }
        }
        if (!browserAction || !backendAvailable) {
            FilledTonalButton(onClick = retry) { Text(stringResource(CoreRes.string.error_try_again)) }
        }
    }
}
