package io.gitlab.marcosfariasdev.tyba.core.extension

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ApiV23Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.23.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.27.0")) }
    }
}
