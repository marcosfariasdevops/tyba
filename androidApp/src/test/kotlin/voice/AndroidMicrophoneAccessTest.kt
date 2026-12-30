package io.gitlab.marcosfariasdev.tyba.voice

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class Asks : ActivityResultLauncher<String>() {
    val asked = mutableListOf<String>()
    override val contract: ActivityResultContract<String, *> = ActivityResultContracts.RequestPermission()

    override fun launch(input: String, options: ActivityOptionsCompat?) {
        asked += input
    }

    override fun unregister() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidMicrophoneAccessTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val access = AndroidMicrophoneAccess(app)

    @Test fun withoutAnActivityNobodyIsAsked() = runBlocking { assertFalse(access.request()) }

    @Test fun theAnswerIsThatOfThePerson() = runBlocking {
        val asks = Asks()
        access.asks = asks
        val first = async(start = CoroutineStart.UNDISPATCHED) { access.request() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { access.request() }
        assertFalse(first.await())
        access.answered(true)
        assertTrue(second.await())
        assertEquals(List(2) { Manifest.permission.RECORD_AUDIO }, asks.asked)
    }

    @Test fun theSettingsAreThoseOfTheApp() {
        access.openSettings()
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened.action)
        assertEquals(app.packageName, opened.data?.schemeSpecificPart)
    }
}
