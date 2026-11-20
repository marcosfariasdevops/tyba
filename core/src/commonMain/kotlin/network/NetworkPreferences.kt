package io.gitlab.marcosfariasdev.tyba.core.network

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set

/** Picks [service]'s default preset. A custom service is picked only with a valid stored URL; see [setCustomDohUrl]. */
public suspend fun Library.pickDohService(service: DohService) {
    if (service == DohService.CUSTOM) {
        if (parseDohUrl(prefValue(DohUrlPref)) != null) set(DohPref, DohProvider.CUSTOM)
        return
    }
    set(DohPref, service.default)
}

/** Picks one preset of a service. */
public suspend fun Library.pickDohVariant(provider: DohProvider) {
    if (provider == DohProvider.CUSTOM) return pickDohService(DohService.CUSTOM)
    set(DohPref, provider)
}

/**
 * Stores [text] as the custom resolver and selects it, in one transaction, so a custom choice never exists without a URL.
 * Returns false and changes nothing when [text] is not an https URL.
 */
public suspend fun Library.setCustomDohUrl(text: String): Boolean {
    val url = parseDohUrl(text) ?: return false
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.settings().put(Setting(DohUrlPref.key, DohUrlPref.encode(url)))
            db.settings().put(Setting(DohPref.key, DohPref.encode(DohProvider.CUSTOM)))
        }
    }
    return true
}

/** Sets the proxy; null for a direct connection. */
public suspend fun Library.setProxy(proxy: ProxySetting?): Unit = set(ProxyPref, proxy)
