package io.gitlab.marcosfariasdev.tyba

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import android.os.Debug
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.MemoryProbe
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import java.io.File
import java.util.concurrent.Executors

private val pssParts = listOf("java-heap", "native-heap", "code", "stack", "graphics", "private-other", "system")

/** Android's own split of the app's memory (PSS by kind, graphics included) and the native heap as malloc sees it. */
private val androidProbe = MemoryProbe {
    val info = Debug.MemoryInfo().also(Debug::getMemoryInfo)
    buildMap {
        put("pss", info.totalPss.toLong())
        pssParts.forEach { k -> info.getMemoryStat("summary.$k")?.toLongOrNull()?.let { put(k, it) } }
        put("native-alloc", Debug.getNativeHeapAllocatedSize() / 1024)
    }
}

class TybaApp(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : Application() {
    override fun onCreate() {
        super.onCreate()
        // why: ADR 0002, the graph comes from Koin; its definitions are lazy, so nothing here touches disk on the main thread (#306)
        startKoin {
            androidContext(this@TybaApp)
            modules(listOf(androidModule) + sharedLogicModules + uiModule)
        }
        // why: filesDir, the crash store and the history all touch disk, which StrictMode forbids on the main thread (#306)
        val io = Executors.newSingleThreadExecutor { Thread(it, "tyba-startup-io").apply { isDaemon = true } }
        io.execute {
            val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "unknown"
            val store = CrashReports.open(filesDir.toOkioPath()) {
                CrashEnvironment(version, "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", "${Build.MANUFACTURER} ${Build.MODEL}")
            }
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            // why: the system's own handler must still run after the report is saved, so Android shows its crash dialog and ends the process
            Thread.setDefaultUncaughtExceptionHandler { thread, e ->
                store.record(thread.name, e)
                previous?.uncaughtException(thread, e)
            }
            val am = getSystemService(ActivityManager::class.java)
            val ram = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem / (1024 * 1024)
            Diagnostics.open(File(filesDir, "diagnostics").toOkioPath(), { io.execute(it) }) {
                mapOf(
                    "app" to version,
                    "os" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    "device" to "${Build.MANUFACTURER} ${Build.MODEL} (${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()})",
                    "ram" to "$ram MB${if (am.isLowRamDevice) ", low-RAM device" else ""}",
                    "app memory class" to "${am.memoryClass} MB, large ${am.largeMemoryClass} MB",
                    "render" to "Android HWUI (GPU)",
                )
            }
        }
        Diagnostics.addProbe(androidProbe)
        Diagnostics.start(CoroutineScope(SupervisorJob() + ioDispatcher))
    }

    // why: a trim request is the system saying memory is short; in the history it explains a drop or a kill that follows
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Diagnostics.mark(if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) "app in background" else "system asked to trim memory (level $level)")
    }
}
