package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException

private const val SCHEMA = "io.gitlab.marcosfariasdev.tyba.SecretVault"
private const val ATTRIBUTE = "purpose"
private const val PURPOSE = "settings-key"
private const val LABEL = "Tyba settings key"
private const val COLLECTION_DEFAULT = "default"
private const val SCHEMA_NONE = 0
private const val ATTRIBUTE_STRING = 0
private const val SEARCH_ALL = 1 shl 1
private const val GERROR_MESSAGE_OFFSET = 8L

// why: JNA binds by name, so these are libsecret's C symbols
@Suppress("FunctionName")
private interface SecretLib : Library {
    fun secret_schema_new(name: String, flags: Int, vararg attributes: Any?): Pointer

    fun secret_password_lookup_sync(schema: Pointer, cancellable: Pointer?, error: PointerByReference, vararg attributes: Any?): Pointer?

    fun secret_password_store_sync(schema: Pointer, collection: String?, label: String, password: String, cancellable: Pointer?, error: PointerByReference, vararg attributes: Any?): Int

    fun secret_password_search_sync(schema: Pointer, flags: Int, cancellable: Pointer?, error: PointerByReference, vararg attributes: Any?): Pointer?

    fun secret_password_free(password: Pointer)
}

// why: JNA binds by name, so these are GLib's C symbols
@Suppress("FunctionName")
private interface GLibLib : Library {
    fun g_list_free_full(list: Pointer, freeFunc: Pointer)

    fun g_error_free(error: Pointer)
}

/**
 * The vault key item through libsecret, one item under a fixed schema and attribute. libsecret picks the backend: in a Flatpak its
 * file keyring keyed by the Secret portal, elsewhere the Secret Service, which prompts to unlock a locked collection.
 */
internal class Libsecret private constructor(private val secret: SecretLib, private val glib: GLibLib, private val objectUnref: Pointer) : Keyring {
    // why: never unreffed: one schema per process (load runs once, for the vault Koin keeps), and it lives for the whole run
    private val schema = secret.secret_schema_new(SCHEMA, SCHEMA_NONE, ATTRIBUTE, ATTRIBUTE_STRING, null)

    override fun lookup(): String? {
        val error = PointerByReference()
        val text = secret.secret_password_lookup_sync(schema, null, error, ATTRIBUTE, PURPOSE, null)
        check(error, "lookup")
        return text?.let {
            try {
                it.getString(0)
            } finally {
                secret.secret_password_free(it)
            }
        }
    }

    override fun exists(): Boolean {
        val error = PointerByReference()
        val list = secret.secret_password_search_sync(schema, SEARCH_ALL, null, error, ATTRIBUTE, PURPOSE, null)
        check(error, "search")
        return list?.also { glib.g_list_free_full(it, objectUnref) } != null
    }

    override fun store(text: String) {
        val error = PointerByReference()
        val stored = secret.secret_password_store_sync(schema, COLLECTION_DEFAULT, LABEL, text, null, error, ATTRIBUTE, PURPOSE, null)
        check(error, "store")
        if (stored == 0) throw SecretVaultException("libsecret did not store the key")
    }

    private fun check(error: PointerByReference, what: String) {
        val e = error.value ?: return
        val message = e.getPointer(GERROR_MESSAGE_OFFSET)?.getString(0).orEmpty()
        glib.g_error_free(e)
        throw SecretVaultException("libsecret $what: $message")
    }

    companion object {
        /** libsecret and GLib, or null when they do not load or the libsecret is older than 0.19 (no search). */
        // why: a missing library or symbol is an UnsatisfiedLinkError, which means no store here rather than a failure
        fun load(): Keyring? = runCatching {
            NativeLibrary.getInstance("secret-1").getFunction("secret_password_search_sync")
            Libsecret(Native.load("secret-1", SecretLib::class.java), Native.load("glib-2.0", GLibLib::class.java), NativeLibrary.getInstance("gobject-2.0").getFunction("g_object_unref"))
        }.getOrNull()
    }
}
