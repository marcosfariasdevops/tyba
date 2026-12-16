package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UploadsTest {
    @Test fun titlesReachGdbusAsQuotedStrings() {
        assertEquals("'[Live] it\\'s on'", gvariant("[Live] it's on"))
        assertEquals("'a\\\\b\\nc'", gvariant("a\\b\nc"))
    }

    @Test fun readsActionAndCloseSignals() {
        val sig = "/org/freedesktop/Notifications: org.freedesktop.Notifications.ActionInvoked (uint32 42, 'default')"
        assertEquals(42L to "open", parseNotificationSignal(sig))
        assertEquals(7L to "open", parseNotificationSignal("/x: org.freedesktop.Notifications.ActionInvoked (uint32 7, 'open')"))
        assertEquals(9L to null, parseNotificationSignal("/x: org.freedesktop.Notifications.NotificationClosed (uint32 9, uint32 2)"))
        assertNull(parseNotificationSignal("/x: org.freedesktop.Notifications.ActionInvoked (uint32 7, 'other')"))
    }

    @Test fun anActionOpensItsItemsOnceAndAClosedOneNothing() {
        val opened = mutableListOf<List<FeedItem>>()
        val targets = NotificationTargets { opened += it }
        val items = listOf<FeedItem>()
        targets.remember(5, items)
        targets.remember(6, items)
        targets.onLine("/x: org.freedesktop.Notifications.NotificationClosed (uint32 6, uint32 2)")
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 6, 'default')")
        assertEquals(0, opened.size)
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 5, 'default')")
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 5, 'default')")
        assertEquals(1, opened.size)
    }
}
