package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidRoomTest {
    @Test fun androidGeneratedDaoCanWriteAndReadOnTheHost() = runTest {
        val db = testDatabase()
        try {
            db.settings().put(Setting("host-test", "written"))
            assertEquals("written", db.settings().get("host-test"))
        } finally {
            db.close()
        }
    }
}
