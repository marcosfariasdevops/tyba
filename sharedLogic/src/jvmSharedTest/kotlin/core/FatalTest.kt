package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FatalTest {
    @Test fun aVmFailureIsFatal() {
        assertTrue(OutOfMemoryError().isFatal())
        assertTrue(StackOverflowError().isFatal())
        assertTrue(InternalError().isFatal())
    }

    @Test fun aBrokenClassPathIsFatal() {
        assertTrue(NoClassDefFoundError().isFatal())
        assertTrue(UnsatisfiedLinkError().isFatal())
    }

    @Test fun anErrorThatIsNotAVmFailureIsNot() {
        assertFalse(AssertionError("parser").isFatal())
        assertFalse(NotImplementedError().isFatal())
        assertFalse(object : Error("own") {}.isFatal())
    }

    @Test fun anExceptionIsNot() {
        assertFalse(IllegalStateException("state").isFatal())
        assertFalse(java.io.IOException("io").isFatal())
    }

    @Test fun aCauseDoesNotMakeItFatal() {
        assertFalse(AssertionError("parser", OutOfMemoryError()).isFatal())
    }
}
