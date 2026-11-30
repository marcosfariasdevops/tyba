package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ApiV23Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.23.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.35.0")) }
    }
}
