package io.gitlab.marcosfariasdev.tyba.notify

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

private const val WORK = "uploads"
private const val MINUTE_MILLIS = 60_000L

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidUploadsTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    private fun workManager(): WorkManager = WorkManager.getInstance(app)

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private fun awaitWork(predicate: (List<WorkInfo>) -> Boolean): List<WorkInfo> {
        val deadline = System.currentTimeMillis() + 5_000
        while (true) {
            idleMain()
            val infos = workManager().getWorkInfosForUniqueWork(WORK).get()
            if (predicate(infos)) return infos
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("uploads work did not reach the expected state: ${infos.map { it.state to it.periodicityInfo?.repeatIntervalMillis }}")
            }
            Thread.sleep(20)
        }
    }

    @Test
    fun backgroundRefreshSchedulesCancelAndIntervalChangesIgnoreNotifications() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor { it.run() }.setTaskExecutor { it.run() }.build(),
        )
        val db = Room.inMemoryDatabaseBuilder<TybaDatabase>(app)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.Unconfined)
            .build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val prefs = PrefStore(db, scope)
        runBlocking {
            prefs.set(NewUploadsPref, false)
            prefs.set(BackgroundRefreshPref, true)
            prefs.set(BackgroundCheckPref, BackgroundCheck.MIN_30)
        }
        AndroidUploads.attach(app, prefs, DeviceState())

        val min30 = 30 * MINUTE_MILLIS
        val hours3 = 180 * MINUTE_MILLIS
        val scheduled = awaitWork { infos ->
            infos.singleOrNull()?.let { it.state == WorkInfo.State.ENQUEUED && it.periodicityInfo?.repeatIntervalMillis == min30 } == true
        }
        assertEquals(min30, scheduled.single().periodicityInfo?.repeatIntervalMillis)

        runBlocking { prefs.set(BackgroundCheckPref, BackgroundCheck.HOURS_3) }
        val changed = awaitWork { infos ->
            infos.singleOrNull()?.let { it.state == WorkInfo.State.ENQUEUED && it.periodicityInfo?.repeatIntervalMillis == hours3 } == true
        }
        assertEquals(WorkInfo.State.ENQUEUED, changed.single().state)

        runBlocking { prefs.set(NewUploadsPref, true) }
        idleMain()
        runBlocking { prefs.set(NewUploadsPref, false) }
        idleMain()
        val stillScheduled = workManager().getWorkInfosForUniqueWork(WORK).get().single()
        assertEquals(WorkInfo.State.ENQUEUED, stillScheduled.state)
        assertEquals(hours3, stillScheduled.periodicityInfo?.repeatIntervalMillis)

        runBlocking { prefs.set(BackgroundRefreshPref, false) }
        val cancelled = awaitWork { infos -> infos.singleOrNull()?.state == WorkInfo.State.CANCELLED }
        assertEquals(WorkInfo.State.CANCELLED, cancelled.single().state)
    }
}
