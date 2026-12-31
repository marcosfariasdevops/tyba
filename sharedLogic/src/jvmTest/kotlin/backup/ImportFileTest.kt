package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ImportFileTest {
    // why: not on the Android host, whose tests run the JVM driver against code compiled for Android's, and the two throw different classes
    @Test fun aFileThatIsNoDatabaseIsRefused() {
        assertFailsWith<IllegalArgumentException> { ImportFile(ByteArray(2048) { 1 }).use { file -> file.database { db -> db.prepare("SELECT * FROM x").close() } } }
    }
}
