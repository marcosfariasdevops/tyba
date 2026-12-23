package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException

/**
 * Stands where the Keychain's vault will: it stores nothing, so a password, a token or a device key is refused instead of kept in plain text.
 * `AesGcmVault` over a Keychain key takes its place once `sharedLogic` has AES-GCM on iOS.
 */
internal object RefusingVault : SecretVault {
    override val store: SecretBackend = SecretBackend.KEYCHAIN

    override suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray = refuse()

    override suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray = refuse()

    private fun refuse(): Nothing = throw SecretVaultException("Not implemented on iOS yet: the Keychain vault")
}
