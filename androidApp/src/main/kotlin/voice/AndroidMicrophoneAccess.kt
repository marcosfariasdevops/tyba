package io.gitlab.marcosfariasdev.tyba.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import kotlinx.coroutines.CompletableDeferred

/** Android asks through the activity on screen, which gives its [asks] and each answer; after a second no it refuses without asking. */
internal class AndroidMicrophoneAccess internal constructor(private val context: Context) : MicrophoneAccess {
    /** The way of the activity on screen to ask for a permission; null while there is none. */
    var asks: ActivityResultLauncher<String>? = null
    private var waiting: CompletableDeferred<Boolean>? = null

    override suspend fun request(): Boolean {
        val launcher = asks ?: return false
        val answer = CompletableDeferred<Boolean>()
        // why: Android drops the question of before when a new one comes, with no answer
        waiting?.complete(false)
        waiting = answer
        launcher.launch(Manifest.permission.RECORD_AUDIO)
        return answer.await()
    }

    /** The person answered, also when it was to an activity that is gone by now. */
    fun answered(allowed: Boolean) {
        waiting?.complete(allowed)
        waiting = null
    }

    override fun openSettings() = context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
