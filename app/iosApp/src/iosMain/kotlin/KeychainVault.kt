@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.VaultKeyItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.storedKeyVault
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanFalse
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.errSecDuplicateItem
import platform.Security.errSecInteractionNotAllowed
import platform.Security.errSecItemNotFound
import platform.Security.errSecMissingEntitlement
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecAttrSynchronizable
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

private const val SERVICE = "io.gitlab.marcosfariasdev.tyba"
private const val ACCOUNT = "vault-key"

/** iOS's vault (ADR 0023): AES-256-GCM under a key the Keychain holds as a generic password, on this device only and never synced to iCloud. */
internal fun keychainVault(ioDispatcher: CoroutineDispatcher): SecretVault = storedKeyVault(SecretBackend.KEYCHAIN, KeychainKeyItem, ioDispatcher)

private object KeychainKeyItem : VaultKeyItem {
    override fun read(): ByteArray? = memScoped {
        val found = alloc<CFTypeRefVar>()
        val status = withItem(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) { SecItemCopyMatching(it, found.ptr) }
        when (status) {
            errSecSuccess -> (CFBridgingRelease(found.value) as? NSData)?.toByteArray() ?: throw SecretVaultException("Keychain returned no data")

            errSecItemNotFound -> null

            // why: a device not unlocked since it started, or an app signed without a keychain group, has no answer; a new key made then would lose every sealed value
            else -> throw keychainFailed("read", status)
        }
    }

    override fun add(key: ByteArray): Boolean {
        val data = CFBridgingRetain(key.usePinned { NSData.create(bytes = it.addressOf(0), length = key.size.convert()) })
        val status = try {
            // why: AfterFirstUnlock, so a background run after a restart still opens the settings once the owner unlocked the device
            withItem(kSecValueData to data, kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly) { SecItemAdd(it, null) }
        } finally {
            CFBridgingRelease(data)
        }
        return when (status) {
            errSecSuccess -> true
            errSecDuplicateItem -> false
            else -> throw keychainFailed("add", status)
        }
    }

    /** Runs [call] on a dictionary that names the item, with [entries] added. */
    private fun withItem(vararg entries: Pair<CFStringRef?, CFTypeRef?>, call: (CFDictionaryRef?) -> Int): Int {
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(ACCOUNT)
        val item = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        try {
            CFDictionaryAddValue(item, kSecClass, kSecClassGenericPassword)
            CFDictionaryAddValue(item, kSecAttrService, service)
            CFDictionaryAddValue(item, kSecAttrAccount, account)
            // why: named in the lookup too, so an item another device synced here is never taken for this device's key
            CFDictionaryAddValue(item, kSecAttrSynchronizable, kCFBooleanFalse)
            for ((name, value) in entries) CFDictionaryAddValue(item, name, value)
            return call(item)
        } finally {
            CFBridgingRelease(item)
            CFBridgingRelease(account)
            CFBridgingRelease(service)
        }
    }
}

private fun keychainFailed(step: String, status: Int): SecretVaultException = when (status) {
    errSecInteractionNotAllowed -> SecretVaultException("Keychain $step failed: the device was not unlocked since it started", reason = SecretFailure.LOCKED)
    errSecMissingEntitlement -> SecretVaultException("Keychain $step failed: the app was signed without a keychain access group", reason = SecretFailure.NOT_ENTITLED)
    else -> SecretVaultException("Keychain $step failed (OSStatus $status)")
}

private fun NSData.toByteArray(): ByteArray = bytes?.readBytes(length.toInt()) ?: ByteArray(0)
