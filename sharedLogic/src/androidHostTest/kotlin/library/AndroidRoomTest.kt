package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import android.content.Context
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidRoomTest {
    @Test fun theHostLoadsTheAndroidLibraryEntryPoint() {
        val libraryOpeners = Class.forName("${Library::class.java.packageName}.OpenLibraryKt")
        assertEquals(Library::class.java, libraryOpeners.getMethod("openLibrary", Context::class.java).returnType)
    }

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
