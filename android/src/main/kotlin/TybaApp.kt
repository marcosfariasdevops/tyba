package io.gitlab.marcosfariasdev.tyba

import android.app.Application
import android.os.Build
import io.gitlab.marcosfariasdev.tyba.core.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.core.crash.CrashReports

class TybaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "unknown"
        val store = CrashReports.open(filesDir) {
            CrashEnvironment(version, "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", "${Build.MANUFACTURER} ${Build.MODEL}")
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        // why: the system's own handler must still run after the report is saved, so Android shows its crash dialog and ends the process
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            store.record(thread.name, e)
            previous?.uncaughtException(thread, e)
        }
    }
}
