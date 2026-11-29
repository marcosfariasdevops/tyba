package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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
            set(DohTrustedUrlPref, url)
            set(DohActivePref, DohChoice(DohProvider.CUSTOM, url))
        }
    }
    return true
}

internal fun Library.dohResolution(): Flow<DohResolution> = combine(pref(DohPref), pref(DohUrlPref), pref(DohTrustedUrlPref), pref(DohActivePref), ::resolveDoh).distinctUntilChanged()

/** The custom resolver URL a backup or another device set and the user has not allowed yet; null when none waits. */
public fun Library.pendingDohUrl(): Flow<String?> = dohResolution().map { it.pending }.distinctUntilChanged()

/** Allows the pending custom resolver; the watcher then applies it. */
public suspend fun Library.confirmDohUrl() {
    val url = dohResolution().first().pending?.let(::parseDohUrl) ?: return
    set(DohTrustedUrlPref, url)
}

/** Drops the pending custom resolver: writes the choice back from the resolver this device uses, so the group learns it. */
public suspend fun Library.keepCurrentDoh() {
    val active = prefValue(DohActivePref) ?: DohChoice(DohProvider.OFF)
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            set(DohPref, active.provider)
            set(DohUrlPref, active.url)
        }
    }
}
