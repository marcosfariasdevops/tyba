package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KeymapPropertyTest {
    private val keys = Arb.element("k", ",", ".", "/", "?", "space", "left", "f5", "-", "=", "a", "1")

    @Test fun aComboParsesBackFromItsStoredForm() = runTest {
        checkAll(props(), keys, Arb.boolean(), Arb.boolean(), Arb.boolean()) { key, ctrl, shift, alt ->
            val combo = KeyCombo(key, ctrl, shift, alt)
            assertEquals(combo, KeyCombo.parse(combo.encoded), combo.encoded)
        }
    }

    @Test fun parseNeverThrows() = runTest {
        checkAll(props(), Arb.string()) { KeyCombo.parse(it) }
    }
}
