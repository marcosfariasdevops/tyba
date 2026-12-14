package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** The proxy and DNS-over-HTTPS settings (docs/network.md), stored in [library]'s device settings, and [AppNetwork] kept on them. */
public class NetworkPreferences(private val library: Library) {
    /** Picks [service]'s default preset. A custom service is picked only with a valid stored URL; see [setCustomDohUrl]. */
    public suspend fun pickDohService(service: DohService) {
        if (service == DohService.CUSTOM) {
            if (parseDohUrl(library.prefValue(DohUrlPref)) != null) library.set(DohPref, DohProvider.CUSTOM)
            return
        }
        library.set(DohPref, service.default)
    }

    /** Picks one preset of a service. */
    public suspend fun pickDohVariant(provider: DohProvider) {
        if (provider == DohProvider.CUSTOM) return pickDohService(DohService.CUSTOM)
        library.set(DohPref, provider)
    }

    /**
     * Stores [text] as the custom resolver and selects it, in one transaction, so a custom choice never exists without a URL.
     * Returns false and changes nothing when [text] is not an https URL.
     */
    public suspend fun setCustomDohUrl(text: String): Boolean {
        val url = parseDohUrl(text) ?: return false
        library.db.useWriterConnection { tx ->
            tx.immediateTransaction {
                library.db.settings().put(Setting(DohUrlPref.key, DohUrlPref.encode(url)))
                library.db.settings().put(Setting(DohPref.key, DohPref.encode(DohProvider.CUSTOM)))
                library.set(DohTrustedUrlPref, url)
                library.set(DohActivePref, DohChoice(DohProvider.CUSTOM, url))
            }
        }
        return true
    }

    internal fun dohResolution(): Flow<DohResolution> = combine(library.pref(DohPref), library.pref(DohUrlPref), library.pref(DohTrustedUrlPref), library.pref(DohActivePref), ::resolveDoh).distinctUntilChanged()

    /** The custom resolver URL a backup or another device set and the user has not allowed yet; null when none waits. */
    public fun pendingDohUrl(): Flow<String?> = dohResolution().map { it.pending }.distinctUntilChanged()

    /** Allows the pending custom resolver; the watcher then applies it. */
    public suspend fun confirmDohUrl() {
        val url = dohResolution().first().pending?.let(::parseDohUrl) ?: return
        library.set(DohTrustedUrlPref, url)
    }

    /** Drops the pending custom resolver: writes the choice back from the resolver this device uses, so the group learns it. */
    public suspend fun keepCurrentDoh() {
        val active = library.prefValue(DohActivePref) ?: DohChoice(DohProvider.OFF)
        library.db.useWriterConnection { tx ->
            tx.immediateTransaction {
                library.set(DohPref, active.provider)
                library.set(DohUrlPref, active.url)
            }
        }
    }

    /** Reads the stored settings into [AppNetwork] once; call before the first request. */
    public suspend fun applyStored() {
        // why: a tunnel that is on starts as "not up", so the first request cannot leave directly while it connects
        val tunnel = if (tunnelWanted(library.prefValue(TunnelOnPref), library.prefValue(TunnelSourcePref), library.prefValue(TunnelServersPref), library.prefValue(TunnelProviderPref))) TunnelRoute(null) else null
        seedDoh()
        val doh = resolveDoh(library.prefValue(DohPref), library.prefValue(DohUrlPref), library.prefValue(DohTrustedUrlPref), library.prefValue(DohActivePref)).use
        AppNetwork.apply(NetworkSettings(library.prefValue(ProxyPref)?.withLogin(library.prefValue(ProxyUserPref), library.prefValue(ProxyPasswordPref)), doh.provider, doh.url, tunnel))
    }

    // why: an install that already had a custom resolver keeps it; only what arrives later is held
    private suspend fun seedDoh() {
        val wanted = library.prefValue(DohPref)
        val url = library.prefValue(DohUrlPref)
        if (library.prefValue(DohTrustedUrlPref) == null) library.set(DohTrustedUrlPref, if (wanted == DohProvider.CUSTOM) parseDohUrl(url).orEmpty() else "")
        if (library.prefValue(DohActivePref) == null) library.set(DohActivePref, resolveDoh(wanted, url, library.prefValue(DohTrustedUrlPref), null).use)
    }

    private fun ProxySetting.withLogin(user: String, password: String) = copy(user = user, password = password)

    /** Stores [proxy] with its login, or clears all three for null; the login is dropped with the proxy so it cannot meet a later one. */
    public suspend fun setProxy(proxy: ProxySetting?) {
        library.set(ProxyPref, proxy)
        library.set(ProxyUserPref, proxy?.user.orEmpty())
        library.set(ProxyPasswordPref, proxy?.password.orEmpty())
    }

    /** The stored proxy with its login. */
    public suspend fun storedProxy(): ProxySetting? = library.prefValue(ProxyPref)?.withLogin(library.prefValue(ProxyUserPref), library.prefValue(ProxyPasswordPref))

    /** Keeps [AppNetwork] on the stored settings as they change. */
    public fun watch(): Job = library.scope.launch {
        // why: the resolver in use is remembered, so a custom URL that arrives later has one to fall back to
        launch { dohResolution().collect { if (it.pending == null && library.prefValue(DohActivePref) != it.use) library.set(DohActivePref, it.use) } }
        // why: the control's route starts empty, so a tunnel that is on counts as "not up" until it has a route and never as off
        val wanted = combine(library.pref(TunnelOnPref), library.pref(TunnelSourcePref), library.pref(TunnelServersPref), library.pref(TunnelProviderPref), ::tunnelWanted).distinctUntilChanged()
        val tunnel = combine(wanted, library.tunnelControl.route) { on, route -> if (on) route ?: TunnelRoute(null) else null }
        combine(
            combine(library.pref(ProxyPref), library.pref(ProxyUserPref), library.pref(ProxyPasswordPref), dohResolution()) { proxy, user, password, doh ->
                NetworkSettings(proxy?.withLogin(user, password), doh.use.provider, doh.use.url)
            },
            tunnel,
        ) { settings, route -> settings.copy(tunnel = route) }.collect(AppNetwork::apply)
    }
}

// why: the stored proxy and resolver are read before anything can make a request, so the first one cannot go around them
internal fun Library.withNetwork(): Library = apply {
    AppNetwork.tunnelHooks = tunnelControl
    tunnelControl.start()
    val network = NetworkPreferences(this)
    runBlocking { network.applyStored() }
    network.watch()
}
