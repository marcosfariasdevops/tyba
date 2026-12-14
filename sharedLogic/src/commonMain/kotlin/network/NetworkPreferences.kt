package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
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
            if (parseDohUrl(library.prefs.prefValue(DohUrlPref)) != null) library.prefs.set(DohPref, DohProvider.CUSTOM)
            return
        }
        library.prefs.set(DohPref, service.default)
    }

    /** Picks one preset of a service. */
    public suspend fun pickDohVariant(provider: DohProvider) {
        if (provider == DohProvider.CUSTOM) return pickDohService(DohService.CUSTOM)
        library.prefs.set(DohPref, provider)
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
                library.prefs.set(DohTrustedUrlPref, url)
                library.prefs.set(DohActivePref, DohChoice(DohProvider.CUSTOM, url))
            }
        }
        return true
    }

    internal fun dohResolution(): Flow<DohResolution> = combine(library.prefs.pref(DohPref), library.prefs.pref(DohUrlPref), library.prefs.pref(DohTrustedUrlPref), library.prefs.pref(DohActivePref), ::resolveDoh).distinctUntilChanged()

    /** The custom resolver URL a backup or another device set and the user has not allowed yet; null when none waits. */
    public fun pendingDohUrl(): Flow<String?> = dohResolution().map { it.pending }.distinctUntilChanged()

    /** Allows the pending custom resolver; the watcher then applies it. */
    public suspend fun confirmDohUrl() {
        val url = dohResolution().first().pending?.let(::parseDohUrl) ?: return
        library.prefs.set(DohTrustedUrlPref, url)
    }

    /** Drops the pending custom resolver: writes the choice back from the resolver this device uses, so the group learns it. */
    public suspend fun keepCurrentDoh() {
        val active = library.prefs.prefValue(DohActivePref) ?: DohChoice(DohProvider.OFF)
        library.db.useWriterConnection { tx ->
            tx.immediateTransaction {
                library.prefs.set(DohPref, active.provider)
                library.prefs.set(DohUrlPref, active.url)
            }
        }
    }

    /** Reads the stored settings into [AppNetwork] once; call before the first request. */
    public suspend fun applyStored() {
        // why: a tunnel that is on starts as "not up", so the first request cannot leave directly while it connects
        val tunnel = if (tunnelWanted(library.prefs.prefValue(TunnelOnPref), library.prefs.prefValue(TunnelSourcePref), library.prefs.prefValue(TunnelServersPref), library.prefs.prefValue(TunnelProviderPref))) TunnelRoute(null) else null
        seedDoh()
        val doh = resolveDoh(library.prefs.prefValue(DohPref), library.prefs.prefValue(DohUrlPref), library.prefs.prefValue(DohTrustedUrlPref), library.prefs.prefValue(DohActivePref)).use
        AppNetwork.apply(NetworkSettings(library.prefs.prefValue(ProxyPref)?.withLogin(library.prefs.prefValue(ProxyUserPref), library.prefs.prefValue(ProxyPasswordPref)), doh.provider, doh.url, tunnel))
    }

    // why: an install that already had a custom resolver keeps it; only what arrives later is held
    private suspend fun seedDoh() {
        val wanted = library.prefs.prefValue(DohPref)
        val url = library.prefs.prefValue(DohUrlPref)
        if (library.prefs.prefValue(DohTrustedUrlPref) == null) library.prefs.set(DohTrustedUrlPref, if (wanted == DohProvider.CUSTOM) parseDohUrl(url).orEmpty() else "")
        if (library.prefs.prefValue(DohActivePref) == null) library.prefs.set(DohActivePref, resolveDoh(wanted, url, library.prefs.prefValue(DohTrustedUrlPref), null).use)
    }

    private fun ProxySetting.withLogin(user: String, password: String) = copy(user = user, password = password)

    /** Stores [proxy] with its login, or clears all three for null; the login is dropped with the proxy so it cannot meet a later one. */
    public suspend fun setProxy(proxy: ProxySetting?) {
        library.prefs.set(ProxyPref, proxy)
        library.prefs.set(ProxyUserPref, proxy?.user.orEmpty())
        library.prefs.set(ProxyPasswordPref, proxy?.password.orEmpty())
    }

    /** The stored proxy with its login. */
    public suspend fun storedProxy(): ProxySetting? = library.prefs.prefValue(ProxyPref)?.withLogin(library.prefs.prefValue(ProxyUserPref), library.prefs.prefValue(ProxyPasswordPref))

    /** Keeps [AppNetwork] on the stored settings as they change. */
    public fun watch(): Job = library.scope.launch {
        // why: the resolver in use is remembered, so a custom URL that arrives later has one to fall back to
        launch { dohResolution().collect { if (it.pending == null && library.prefs.prefValue(DohActivePref) != it.use) library.prefs.set(DohActivePref, it.use) } }
        // why: the control's route starts empty, so a tunnel that is on counts as "not up" until it has a route and never as off
        val wanted = combine(library.prefs.pref(TunnelOnPref), library.prefs.pref(TunnelSourcePref), library.prefs.pref(TunnelServersPref), library.prefs.pref(TunnelProviderPref), ::tunnelWanted).distinctUntilChanged()
        val tunnel = combine(wanted, library.tunnelControl.route) { on, route -> if (on) route ?: TunnelRoute(null) else null }
        combine(
            combine(library.prefs.pref(ProxyPref), library.prefs.pref(ProxyUserPref), library.prefs.pref(ProxyPasswordPref), dohResolution()) { proxy, user, password, doh ->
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
