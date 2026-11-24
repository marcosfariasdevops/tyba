package io.gitlab.marcosfariasdev.tyba.reach

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.ui.BackgroundReach
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Runs [SyncKeepAliveService] while sync is on and "Keep this device reachable" is on (ADR 0038). */
object Reachable {
    fun attach(context: Context, lib: Library) {
        val app = context.applicationContext
        MainScope().launch {
            combine(lib.pref(SyncOnPref), lib.pref(SyncReachablePref)) { on, reachable -> on && reachable }.distinctUntilChanged().collect { run ->
                if (run) SyncKeepAliveService.start(app) else SyncKeepAliveService.stop(app)
            }
        }
    }
}

/** The battery-optimisation exemption of this app, asked through the system dialog from [activity]. */
class AndroidBackgroundReach(private val activity: Activity) : BackgroundReach {
    private val power = activity.getSystemService(PowerManager::class.java)
    private val exempt = MutableStateFlow(read())

    override val batteryExempt: StateFlow<Boolean> get() = exempt

    /** Reads the exemption again; the user may have changed it in the system settings. */
    fun refresh() { exempt.value = read() }

    override fun requestBatteryExemption() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${activity.packageName}"))
        // why: some makers remove the direct dialog; the list of all apps is the fallback
        runCatching { activity.startActivity(direct) }.onFailure {
            runCatching { activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    private fun read(): Boolean = power?.isIgnoringBatteryOptimizations(activity.packageName) == true
}

/** Starts the service again after a reboot when both switches are on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        MainScope().launch {
            try {
                val lib = AndroidDownloads.library(context)
                if (lib.prefValue(SyncOnPref) && lib.prefValue(SyncReachablePref)) SyncKeepAliveService.start(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
