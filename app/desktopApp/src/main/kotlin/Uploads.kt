package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.TrayState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NEW_UPLOADS_SHOWN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsText
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.newUploadsTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.openActionLabel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** While background refresh is on, a refresh round every [BackgroundCheckPref], whether or not new-upload notifications are on and open window or not; [quiet] says the user is looking at the app. */
fun watchUploads(
    prefs: PrefStore,
    feed: FeedRepository,
    device: DeviceState,
    scope: CoroutineScope,
    tray: TrayState,
    quiet: () -> Boolean,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    open: (List<FeedItem>) -> Unit,
) {
    val targets = NotificationTargets(open)
    device.onNewUploads = { works -> if (!quiet()) notify(works, tray, targets, ioDispatcher) }
    scope.launch {
        combine(prefs.pref(BackgroundRefreshPref), prefs.pref(BackgroundCheckPref)) { on, every -> on to every }.collectLatest { (on, every) ->
            while (on) {
                delay(TimeUnit.MINUTES.toMillis(every.minutes))
                feed.refreshLater(RefreshMode.SMART, RefreshTrigger.BACKGROUND)
            }
        }
    }
}

private suspend fun notify(works: List<UploadWork>, tray: TrayState, targets: NotificationTargets, ioDispatcher: CoroutineDispatcher) {
    val label = openActionLabel()
    val shown = works.take(NEW_UPLOADS_SHOWN)
    val prepared = shown.map { work -> work to (newUploadsTitle(work) to newUploadsText(work)) }
    val ids = withContext(ioDispatcher) {
        targets.listen()
        prepared.map { (_, text) -> freedesktopNotify(text.first, text.second, label) }
    }
    prepared.forEachIndexed { i, (work, text) ->
        val id = ids[i]
        if (id == null) {
            tray.sendNotification(Notification(text.first, text.second))
        } else {
            targets.remember(id, listOf(work.firstUnseen))
        }
    }
    if (works.size > NEW_UPLOADS_SHOWN) {
        val rest = works.drop(NEW_UPLOADS_SHOWN)
        val title = newUploadsSummary(works.size)
        val lines = rest.take(NEW_UPLOADS_SHOWN).map { work -> newUploadsTitle(work) to newUploadsText(work) }
        val body = lines.joinToString("\n") { (name, text) -> "$name: $text" }
        val id = withContext(ioDispatcher) {
            targets.listen()
            freedesktopNotify(title, body, label)
        }
        if (id == null) {
            tray.sendNotification(Notification(title, body))
        } else {
            targets.remember(id, works.map { it.firstUnseen })
        }
    }
}

private val GET_SERVER = listOf(
    "gdbus", "call", "--session", "--dest", "org.freedesktop.Notifications", "--object-path", "/org/freedesktop/Notifications",
    "--method", "org.freedesktop.Notifications.GetServerInformation",
)

/** Whether a desktop notification service answers, the one [freedesktopNotify] posts to. */
internal fun notificationServiceAnswers(): Boolean = gdbusAnswer(GET_SERVER) != null

/** Where a new upload can show as a notification: the [service], else the balloon of the [awtTray], which a native tray item has none of. */
internal fun desktopNotifications(service: Boolean, awtTray: Boolean): DesktopNotifications = when {
    service -> DesktopNotifications.SERVICE
    awtTray -> DesktopNotifications.TRAY
    else -> DesktopNotifications.NONE
}

/** What each posted notification opens when its default or Open action is invoked; the listener is one `gdbus monitor` for the app's life. */
internal class NotificationTargets(private val open: (List<FeedItem>) -> Unit) {
    private val posted = ConcurrentHashMap<Long, List<FeedItem>>()

    @Volatile private var monitor: Process? = null

    fun remember(id: Long, items: List<FeedItem>) {
        if (posted.size >= MAX_REMEMBERED) posted.keys.minOrNull()?.let(posted::remove)
        posted[id] = items
    }

    @Synchronized fun listen() {
        if (monitor?.isAlive == true) return
        monitor = try {
            ProcessBuilder("gdbus", "monitor", "--session", "--dest", "org.freedesktop.Notifications").redirectErrorStream(true).start().also { p ->
                Thread({ p.inputStream.bufferedReader().forEachLine(::onLine) }, "notification-actions").apply { isDaemon = true }.start()
            }
        } catch (ignored: IOException) {
            null
        }
    }

    internal fun onLine(line: String) {
        val (id, action) = parseNotificationSignal(line) ?: return
        if (action == null) {
            posted.remove(id)
        } else {
            posted.remove(id)?.let(open)
        }
    }
}

private const val MAX_REMEMBERED = 20

private val ACTION_INVOKED = Regex("""\.ActionInvoked \(uint32 (\d+), '(?:default|open)'\)""")
private val CLOSED = Regex("""\.NotificationClosed \(uint32 (\d+), uint32 \d+\)""")

/** The id of a notification whose default or Open action fired (with the action), or that closed (with null), from a `gdbus monitor` line; null for anything else. */
internal fun parseNotificationSignal(line: String): Pair<Long, String?>? {
    ACTION_INVOKED.find(line)?.let { return it.groupValues[1].toLong() to "open" }
    return CLOSED.find(line)?.let { it.groupValues[1].toLong() to null }
}

// why: AWT's tray balloons do not reach the Linux notification daemon; gdbus comes with the runtime (like the settings portal), so no DBus library
private fun freedesktopNotify(title: String, body: String, openLabel: String): Long? = try {
    val p = ProcessBuilder(
        "gdbus", "call", "--session", "--dest", "org.freedesktop.Notifications", "--object-path", "/org/freedesktop/Notifications",
        "--method", "org.freedesktop.Notifications.Notify", gvariant("Tyba"), "0", gvariant("io.gitlab.marcosfariasdev.tyba"),
        gvariant(title), gvariant(body), "@as ['default', ${gvariant(openLabel)}, 'open', ${gvariant(openLabel)}]", "@a{sv} {}",
        // why: typed, because gdbus reads a bare -1 as an option
        "int32 -1",
    ).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText()
    if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0) Regex("""uint32 (\d+)""").find(out)?.groupValues?.get(1)?.toLong() else null
} catch (ignored: IOException) {
    null
} catch (_: InterruptedException) {
    // why: the caller's thread was interrupted while it waited on the process; keep the flag and answer as for a missing tool
    Thread.currentThread().interrupt()
    null
}

/** [s] as a GVariant text string, so gdbus never reads a title like "[Live] x" as an array. */
internal fun gvariant(s: String): String = "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n") + "'"
