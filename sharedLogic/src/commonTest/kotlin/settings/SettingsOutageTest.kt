package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohActivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.startAppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** What follows the stored settings while the database cannot be read for a moment after the start. */
class SettingsOutageTest {
    private val proxy = ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050)

    private fun check(block: suspend (TestGraph) -> Unit) = runBlocking {
        val lib = TestGraph(testDatabase())
        try {
            withTimeout(20_000) { block(lib) }
        } finally {
            lib.stop()
        }
    }

    private suspend fun TestGraph.sql(vararg statements: String) = db.useWriterConnection { c ->
        c.immediateTransaction { statements.forEach { execSQL(it) } }
    }

    // why: the row tells the open queries to read again, and they then find no table
    private suspend fun TestGraph.breakSettings() = sql("INSERT INTO settings (`key`, value) VALUES ('test.outage', '1')", "ALTER TABLE settings RENAME TO settings_away")

    private suspend fun TestGraph.mendSettings() = sql("ALTER TABLE settings_away RENAME TO settings")

    @Test fun `requests fail closed while the settings cannot be read, and go on with the newest ones after`() = check { lib ->
        startAppNetwork(lib.network, lib.tunnelControl, NetworkPreferences(lib))
        lib.network.ensureTunnel()
        lib.breakSettings()
        // why: torrents and Telegram hold their own connections and close them on a tunnel that is not up
        lib.network.changes.first { it.tunnel == TunnelRoute(null) }
        while (!lib.network.addressHidden) delay(10)
        assertFailsWith<IOException> { lib.network.awaitStored() }
        assertTrue(lib.network.routed)
        lib.mendSettings()
        lib.prefs.set(ProxyPref, proxy)
        lib.network.changes.first { it.proxy == proxy && it.tunnel == null }
        while (runCatchingExceptions { lib.network.awaitStored() }.isFailure) delay(10)
    }

    @Test fun `a resolver that cannot be remembered does not stop the settings from applying`() = check { lib ->
        startAppNetwork(lib.network, lib.tunnelControl, NetworkPreferences(lib))
        lib.network.ensureTunnel()
        lib.sql("CREATE TRIGGER no_active BEFORE INSERT ON settings WHEN NEW.`key` = '${DohActivePref.key}' BEGIN SELECT RAISE(ABORT, 'refused'); END")
        lib.prefs.set(DohPref, DohProvider.QUAD9)
        lib.network.changes.first { it.doh == DohProvider.QUAD9 }
        lib.prefs.set(ProxyPref, proxy)
        assertEquals(DohProvider.QUAD9, lib.network.changes.first { it.proxy == proxy }.doh)
    }

    @Test fun `the app lock follows its settings again after they could not be read`() = check { lib ->
        val lock = AppLock.following(lib.prefs, lib.clock, lib.scope, LockCheck.SYSTEM)
        lock.state.first { it == LockState.OPEN }
        lib.outage()
        lib.prefs.set(AppLockPref, true)
        assertTrue(lock.enabled.first { it })
    }

    @Test fun `sync may use no network while its settings cannot be read`() = check { lib ->
        val seen = MutableStateFlow<NetworkVerdict?>(null)
        lib.scope.launch { lib.get<NetworkPolicy>().syncNetworkVerdict().collect { seen.value = it } }
        val allowed = seen.first { it != null }
        assertTrue(allowed != NetworkVerdict.NONE)
        lib.breakSettings()
        seen.first { it == NetworkVerdict.NONE }
        lib.mendSettings()
        seen.first { it == allowed }
    }

    @Test fun `a setting held in memory follows its row again after it could not be read`() = check { lib ->
        val on = lib.prefs.prefState(AppLockPref)
        lib.prefs.prefRows.first { it != null }
        lib.outage()
        lib.prefs.set(AppLockPref, true)
        assertTrue(on.first { it })
    }

    // why: what reads the settings here fails in the same round as what the test looks at, so the outage has reached that too
    private suspend fun TestGraph.outage() {
        val reader = scope.async { runCatchingExceptions { prefs.pref(AppLockPref).collect {} } }
        prefs.pref(AppLockPref).first()
        breakSettings()
        assertTrue(reader.await().isFailure)
        mendSettings()
    }
}
