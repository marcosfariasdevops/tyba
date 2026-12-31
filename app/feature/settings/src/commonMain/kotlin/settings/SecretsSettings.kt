package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_extensions
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_network
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_telegram
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_trackers
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_no_store
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_not_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_sign_in_unreadable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_sign_in_withheld
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_android_keystore
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_keychain
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_locked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_not_entitled
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_system_keyring
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_unavailable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_unavailable_unknown
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_windows_data_protection
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_stored_in
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_unreadable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_warning
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The secret state of this device, with the stored value on the first frame: the vault is known before the rows load. */
@Composable
fun rememberSecretState(prefs: PrefStore): SecretState {
    val initial = remember(prefs) {
        SecretState(if (prefs.secretStore == null) SecretStore.PLAIN else SecretStore.SEALED)
    }
    val flow = remember(prefs) { prefs.secretState }
    return flow.collectAsStateWithLifecycle(initialValue = initial).value
}

/** The Secrets row of Privacy & security › App lock: where secrets are stored, a warning without a working store, and the sign-ins to enter again. */
@Composable
fun SecretsRow(model: SettingsModel) {
    val prefs = model.prefs
    val state = rememberSecretState(prefs)
    val vault = prefs.secretStore
    val warning = state.store != SecretStore.SEALED
    val support = when (state.store) {
        SecretStore.SEALED -> {
            val name = vault?.let { storeName(it) }.orEmpty()
            stringResource(SettingsRes.string.secrets_stored_in, name)
        }

        SecretStore.PLAIN -> stringResource(SettingsRes.string.secrets_no_store)

        SecretStore.UNAVAILABLE -> storeFailureText(vault, state.failure)
    }
    SettingRow(
        Setting.secrets,
        hint = null,
        modifier = Modifier.testTag("secrets-row"),
        supporting = { SecretSupport(support, warning) },
    )
    if (state.unreadable.isNotEmpty()) {
        val groups = SecretGroup.entries.filter { group -> state.unreadable.any { secretGroup(it) == group } }
        val labels = groups.map { stringResource(groupLabel(it)) }
        Box(Modifier.testTag("secrets-unreadable")) {
            SettingNote(stringResource(SettingsRes.string.secrets_unreadable, labels.joinToString(", ")), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** The short warning on the row of the sign-in kept under [keys]: to enter it again when it no longer opens, or that it is kept while the store withholds it; null when it reads. */
fun savedSignInWarning(state: SecretState, vararg keys: String): (@Composable () -> Unit)? = when {
    keys.any { it in state.unreadable } -> SettingsRes.string.secrets_sign_in_unreadable
    keys.any { it in state.withheld } -> SettingsRes.string.secrets_sign_in_withheld
    else -> null
}?.let { text -> { WarningLine(stringResource(text)) } }

@Composable
private fun SecretSupport(text: String, warning: Boolean) {
    if (warning) {
        WarningLine(text)
    } else {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WarningLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(Icons.Default.Warning, stringResource(SettingsRes.string.secrets_warning), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

/** Why [store] keeps no secret now, and when it will; [store] is null when this device has none and [failure] when it is not known. */
@Composable
internal fun storeFailureText(store: SecretBackend?, failure: SecretFailure?): String = if (store != null) {
    stringResource(unavailableText(failure), storeName(store))
} else {
    stringResource(SettingsRes.string.secrets_store_unavailable_unknown)
}

/** What to say where the user entered a secret that [store] refused with [failure]: that it was not saved, and why. */
@Composable
fun secretNotSavedText(store: SecretBackend?, failure: SecretFailure?): String = stringResource(SettingsRes.string.secrets_not_saved, storeFailureText(store, failure))

private fun unavailableText(failure: SecretFailure?): StringResource = when (failure) {
    SecretFailure.LOCKED -> SettingsRes.string.secrets_store_locked
    SecretFailure.NOT_ENTITLED -> SettingsRes.string.secrets_store_not_entitled
    SecretFailure.DOES_NOT_OPEN, SecretFailure.STORE_FAILED, null -> SettingsRes.string.secrets_store_unavailable
}

@Composable
private fun storeName(store: SecretBackend): String = stringResource(
    when (store) {
        SecretBackend.ANDROID_KEYSTORE -> SettingsRes.string.secrets_store_android_keystore
        SecretBackend.SYSTEM_KEYRING -> SettingsRes.string.secrets_store_system_keyring
        SecretBackend.KEYCHAIN -> SettingsRes.string.secrets_store_keychain
        SecretBackend.WINDOWS_DATA_PROTECTION -> SettingsRes.string.secrets_store_windows_data_protection
    },
)

private fun groupLabel(group: SecretGroup): StringResource = when (group) {
    SecretGroup.NETWORK -> SettingsRes.string.secrets_group_network
    SecretGroup.TRACKERS -> SettingsRes.string.secrets_group_trackers
    SecretGroup.EXTENSIONS -> SettingsRes.string.secrets_group_extensions
    SecretGroup.TELEGRAM -> SettingsRes.string.secrets_group_telegram
    SecretGroup.OTHER -> SettingsRes.string.secrets_group_other
}
