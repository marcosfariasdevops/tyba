package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SystemChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SystemRefresh
import kotlinx.coroutines.flow.MutableStateFlow
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNUserNotificationCenter

/** What the person allows in iOS's settings, read again each time the app comes back from there. */
internal class IosSystemChecks : SystemChecks {
    override val notificationsAllowed = MutableStateFlow(true)
    override val refresh = MutableStateFlow(SystemRefresh.ALLOWED)

    init {
        read()
        onEvery(UIApplicationDidBecomeActiveNotification) { read() }
    }

    fun read() {
        refresh.value = systemRefresh()
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { notificationsAllowed.value = it?.authorizationStatus != UNAuthorizationStatusDenied }
    }

    override fun openSettings() {
        NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }
}
