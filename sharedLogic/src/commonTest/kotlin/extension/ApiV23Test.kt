package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ApiV23Test {
    @Test fun minApi() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }
}
