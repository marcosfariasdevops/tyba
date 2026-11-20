package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.TrayState
import io.gitlab.marcosfariasdev.tyba.core.library.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.NEW_UPLOADS_SHOWN
import io.gitlab.marcosfariasdev.tyba.core.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.refreshLater
import io.gitlab.marcosfariasdev.tyba.ui.newUploadsSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** While new-upload notifications are on, a refresh round every [BackgroundCheckPref], open window or not; [quiet] says the user is looking at the app. */
fun watchUploads(library: Library, scope: CoroutineScope, tray: TrayState, quiet: () -> Boolean) {
    library.onNewUploads = { items -> if (!quiet()) notify(items, tray) }
    scope.launch {
        combine(library.pref(NewUploadsPref), library.pref(BackgroundCheckPref)) { on, every -> on to every }.collectLatest { (on, every) ->
            while (on) {
                delay(TimeUnit.MINUTES.toMillis(every.minutes))
                library.refreshLater()
            }
        }
    }
}

private suspend fun notify(items: List<FeedItem>, tray: TrayState) {
    val (title, body) = if (items.size == 1) items[0].creatorName to items[0].title
    else newUploadsSummary(items.size) to items.take(NEW_UPLOADS_SHOWN).joinToString("\n") { "${it.creatorName}: ${it.title}" }
    if (!withContext(Dispatchers.IO) { freedesktopNotify(title, body) }) tray.sendNotification(Notification(title, body))
}

// why: AWT's tray balloons do not reach the Linux notification daemon; gdbus comes with the runtime (like the settings portal), so no DBus library
private fun freedesktopNotify(title: String, body: String): Boolean = try {
    val p = ProcessBuilder(
        "gdbus", "call", "--session", "--dest", "org.freedesktop.Notifications", "--object-path", "/org/freedesktop/Notifications",
        "--method", "org.freedesktop.Notifications.Notify", gvariant("Tyba"), "0", gvariant("io.gitlab.marcosfariasdev.tyba"),
        gvariant(title), gvariant(body), "@as []", "@a{sv} {}",
        // why: typed, because gdbus reads a bare -1 as an option
        "int32 -1",
    ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
} catch (e: Exception) {
    false
}

/** [s] as a GVariant text string, so gdbus never reads a title like "[Live] x" as an array. */
internal fun gvariant(s: String): String = "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n") + "'"
