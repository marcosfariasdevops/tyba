package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FatalTest {
    @Test fun aVmFailureIsFatal() {
        assertTrue(OutOfMemoryError("test").isFatal())
        assertTrue(InternalError("test").isFatal())
        assertTrue(UnknownError("test").isFatal())
    }

    @Test fun aStackOverflowIsNotFatal() {
        assertFalse(StackOverflowError().isFatal(), "it has unwound when caught, and a source's own data can cause it, on every launch")
    }

    @Test fun aClassThatDoesNotLinkIsNotFatal() {
        assertFalse(NoClassDefFoundError("test").isFatal(), "an extension that does not link fails that source")
        assertFalse(UnsatisfiedLinkError("test").isFatal())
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
        assertFalse(AssertionError("parser", OutOfMemoryError("test")).isFatal())
    }
}
