package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PrefPropertyTest {
    private val bool = boolPref("p.bool", PrefScope.SYNCED, default = false)
    private val text = stringPref("p.text", PrefScope.SYNCED, default = "d")
    private val maybe = optionalStringPref("p.maybe", PrefScope.SYNCED)
    private val kind = enumPref("p.kind", PrefScope.SYNCED, BackupSection.TITLES)

    @Test fun everyCodecDecodesWhatItEncodes() = runTest {
        checkAll(props(), Arb.boolean(), Arb.string(), Arb.enum<BackupSection>()) { b, s, e ->
            assertEquals(b, bool.decode(bool.encode(b)))
            assertEquals(s, text.decode(text.encode(s)))
            assertEquals(s, maybe.decode(maybe.encode(s)))
            assertEquals(e, kind.decode(kind.encode(e)))
        }
    }

    @Test fun aStoredValueReadsBackAndTheDefaultIsNotStored() = runTest {
        val lib = testGraph()
        checkAll(props(60), Arb.boolean(), Arb.string(), Arb.enum<BackupSection>()) { b, s, e ->
            lib.prefs.set(bool, b)
            lib.prefs.set(text, s)
            lib.prefs.set(maybe, s)
            lib.prefs.set(kind, e)
            assertEquals(b, lib.prefs.prefValue(bool))
            assertEquals(s, lib.prefs.prefValue(text))
            assertEquals(s, lib.prefs.prefValue(maybe))
            assertEquals(e, lib.prefs.prefValue(kind))
            assertEquals(b != bool.default, lib.db.settings().get(bool.key) != null)
            assertEquals(s != text.default, lib.db.settings().get(text.key) != null)
        }
        lib.prefs.set(maybe, null)
        assertNull(lib.db.settings().get(maybe.key))
    }

    @Test fun textThatIsNotAValueReadsAsTheDefault() = runTest {
        checkAll(props(), Arb.string()) { raw ->
            assertEquals(raw.toBooleanStrictOrNull(), bool.decode(raw))
            assertEquals(BackupSection.entries.firstOrNull { it.name == raw }, kind.decode(raw))
        }
    }
}
