package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.out_of_memory_notice
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_connect_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_devices
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_quit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_still_running
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_still_running_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tray_sync_now
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The desktop tray's texts, in the app's language. */
class TrayTexts(val open: String, val refresh: String, val quit: String, val devices: String, val connectDevice: String, val syncNow: String)

@Composable
fun trayTexts(): TrayTexts = TrayTexts(
    stringResource(Res.string.tray_open),
    stringResource(Res.string.tray_refresh),
    stringResource(Res.string.tray_quit),
    stringResource(Res.string.tray_devices),
    stringResource(Res.string.tray_connect_device),
    stringResource(Res.string.tray_sync_now),
)

/** The summary line of a desktop notification about [count] new uploads. */
suspend fun newUploadsSummary(count: Int): String = getPluralString(Res.plurals.notify_summary, count, count)

/** The notification shown the first time closing the window leaves the app in the tray. */
suspend fun inTrayNotice(): Pair<String, String> = getString(Res.string.tray_still_running) to getString(Res.string.tray_still_running_hint)

/** The desktop's notice after it ran out of memory, pointing at [crashLog]. */
suspend fun outOfMemoryNotice(crashLog: String): String = getString(Res.string.out_of_memory_notice, crashLog)

/** The label of a desktop notification's Open action. */
suspend fun openActionLabel(): String = getString(Res.string.tray_open)

/** The version the About page shows, or "unknown" when it cannot be read; the desktop puts it in crash reports. */
suspend fun appVersion(): String = runCatchingContained { Res.readBytes("files/about/version.txt").decodeToString().trim() }.getOrDefault("unknown")
