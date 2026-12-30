package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.keptUp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** The proxy and DNS-over-HTTPS settings (docs/network.md), stored in the device settings, and [AppNetwork] kept on them. */
public class NetworkPreferences(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    private val tunnelControl: TunnelControl,
    /** The network the stored settings apply to. */
    private val network: AppNetwork,
) {
    /** Picks [service]'s default preset. A custom service is picked only with a valid stored URL; see [setCustomDohUrl]. */
    public suspend fun pickDohService(service: DohService) {
        if (service == DohService.CUSTOM) {
            if (parseDohUrl(prefs.prefValue(DohUrlPref)) != null) prefs.set(DohPref, DohProvider.CUSTOM)
            return
        }
        prefs.set(DohPref, service.default)
    }

    /** Picks one preset of a service. */
    public suspend fun pickDohVariant(provider: DohProvider) {
        if (provider == DohProvider.CUSTOM) return pickDohService(DohService.CUSTOM)
        prefs.set(DohPref, provider)
    }

    /**
     * Stores [text] as the custom resolver and selects it, in one transaction, so a custom choice never exists without a URL.
     * Returns false and changes nothing when [text] is not an https URL.
     */
    public suspend fun setCustomDohUrl(text: String): Boolean {
        val url = parseDohUrl(text) ?: return false
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.settings().put(Setting(DohUrlPref.key, DohUrlPref.encode(url)))
                db.settings().put(Setting(DohPref.key, DohPref.encode(DohProvider.CUSTOM)))
                prefs.set(DohTrustedUrlPref, url)
                prefs.set(DohActivePref, DohChoice(DohProvider.CUSTOM, url))
            }
        }
        return true
    }

    internal fun dohResolution(): Flow<DohResolution> = combine(prefs.pref(DohPref), prefs.pref(DohUrlPref), prefs.pref(DohTrustedUrlPref), prefs.pref(DohActivePref), ::resolveDoh).distinctUntilChanged()

    /** The custom resolver URL a backup or another device set and the user has not allowed yet; null when none waits. */
    public fun pendingDohUrl(): Flow<String?> = dohResolution().map { it.pending }.distinctUntilChanged()

    /** Allows the pending custom resolver; the watcher then applies it. */
    public suspend fun confirmDohUrl() {
        val url = dohResolution().first().pending?.let(::parseDohUrl) ?: return
        prefs.set(DohTrustedUrlPref, url)
    }

    /** Drops the pending custom resolver: writes the choice back from the resolver this device uses, so the group learns it. */
    public suspend fun keepCurrentDoh() {
        val active = prefs.prefValue(DohActivePref) ?: DohChoice(DohProvider.OFF)
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                prefs.set(DohPref, active.provider)
                prefs.set(DohUrlPref, active.url)
            }
        }
    }

    /** Reads the stored settings into [AppNetwork] once; call before the first request. */
    public suspend fun applyStored() {
        // why: a tunnel that is on starts as "not up", so the first request cannot leave directly while it connects
        val tunnel = if (tunnelWanted(prefs.prefValue(TunnelOnPref), prefs.prefValue(TunnelSourcePref), prefs.prefValue(TunnelServersPref), prefs.prefValue(TunnelProviderPref))) TunnelRoute(null) else null
        seedDoh()
        val doh = resolveDoh(prefs.prefValue(DohPref), prefs.prefValue(DohUrlPref), prefs.prefValue(DohTrustedUrlPref), prefs.prefValue(DohActivePref)).use
        network.apply(NetworkSettings(prefs.prefValue(ProxyPref)?.withLogin(prefs.prefValue(ProxyUserPref), prefs.prefValue(ProxyPasswordPref)), doh.provider, doh.url, tunnel))
    }

    // why: an install that already had a custom resolver keeps it; only what arrives later is held
    private suspend fun seedDoh() {
        val wanted = prefs.prefValue(DohPref)
        val url = prefs.prefValue(DohUrlPref)
        if (prefs.prefValue(DohTrustedUrlPref) == null) prefs.set(DohTrustedUrlPref, if (wanted == DohProvider.CUSTOM) parseDohUrl(url).orEmpty() else "")
        if (prefs.prefValue(DohActivePref) == null) prefs.set(DohActivePref, resolveDoh(wanted, url, prefs.prefValue(DohTrustedUrlPref), null).use)
    }

    private fun ProxySetting.withLogin(user: String, password: String) = copy(user = user, password = password)

    /**
     * Stores [proxy] with its login, or clears all three for null; the login is dropped with the proxy so it cannot meet a later one.
     * All or nothing: when the secret store refuses the login, the stored proxy stays as it was and the reason is returned.
     */
    public suspend fun setProxy(proxy: ProxySetting?): SecretFailure? {
        // why: asked outside the transaction, so a keyring prompt on the first use of the vault key does not hold the database writer
        if (!proxy?.user.isNullOrEmpty() || !proxy?.password.isNullOrEmpty()) prefs.secrets.refusal(ProxyPasswordPref.key)?.let { return it }
        return secretRefusal {
            prefs.atOnce {
                prefs.set(ProxyPref, proxy)
                prefs.set(ProxyUserPref, proxy?.user.orEmpty())
                prefs.set(ProxyPasswordPref, proxy?.password.orEmpty())
            }
        }
    }

    /** The stored proxy with its login. */
    public suspend fun storedProxy(): ProxySetting? = prefs.prefValue(ProxyPref)?.withLogin(prefs.prefValue(ProxyUserPref), prefs.prefValue(ProxyPasswordPref))

    /** Applies the stored settings once, then keeps [AppNetwork] on them as they change; the job completes once the stored ones apply. */
    internal fun start(): Job = scope.launch {
        applyStored()
        // why: started only now, so a change it applies can never be overwritten by the older stored snapshot
        watch()
    }

    /** Keeps [AppNetwork] on the stored settings as they change, and closed while they cannot be read. */
    public fun watch(): Job = scope.launch {
        // why: the resolver in use is remembered, so a custom URL that arrives later has one to fall back to
        launch { dohResolution().onEach { if (it.pending == null && prefs.prefValue(DohActivePref) != it.use) prefs.set(DohActivePref, it.use) }.keptUp().collect() }
        // why: the control's route starts empty, so a tunnel that is on counts as "not up" until it has a route and never as off
        val wanted = combine(prefs.pref(TunnelOnPref), prefs.pref(TunnelSourcePref), prefs.pref(TunnelServersPref), prefs.pref(TunnelProviderPref), ::tunnelWanted).distinctUntilChanged()
        val tunnel = combine(wanted, tunnelControl.route) { on, route -> if (on) route ?: TunnelRoute(null) else null }
        combine(
            combine(prefs.pref(ProxyPref), prefs.pref(ProxyUserPref), prefs.pref(ProxyPasswordPref), dohResolution()) { proxy, user, password, doh ->
                NetworkSettings(proxy?.withLogin(user, password), doh.use.provider, doh.use.url)
            },
            tunnel,
        ) { settings, route -> settings.copy(tunnel = route) }.onEach(network::apply).keptUp { network.loseStored() }.collect()
    }
}

// why: the stored proxy, resolver and tunnel apply in a start-up coroutine that every connection waits for (AppNetwork.awaitStored), so the first request cannot go around them and no thread waits on the database; it is set before the tunnel control starts, so the control's own requests wait too

/** Puts [network] on the stored proxy, resolver and tunnel and keeps it there; the platform runs it once per process, before the app's first request. */
public fun startAppNetwork(network: AppNetwork, tunnelControl: TunnelControl, preferences: NetworkPreferences) {
    network.tunnelHooks = tunnelControl
    network.startup = preferences.start()
    tunnelControl.start()
}
