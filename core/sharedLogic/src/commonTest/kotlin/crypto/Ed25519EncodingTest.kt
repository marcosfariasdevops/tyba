package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun String.unhex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }

private const val IDENTITY = "0100000000000000000000000000000000000000000000000000000000000000"
private const val P_MINUS_1 = "ecffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff7f"
private const val P = "edffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff7f"
private const val ZERO = "0000000000000000000000000000000000000000000000000000000000000000"

/** RFC 8032's first test vector: an empty message. */
private const val PUBLIC_POINT = "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a"
private const val R = "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155"
private const val S = "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"

// why: the group order L, and S + L, which satisfies the same equation as S
private const val L = "edd3f55c1a631258d69cf7a2def9de1400000000000000000000000000000010"
private const val S_PLUS_L = "4c8c7872aa064e049dbb3013fbf29380d25bf5f0595bbe24655141438e7a101b"

class Ed25519EncodingTest {
    // why: each platform's verifier must refuse what the strict encoding rules refuse, so an input is not valid on one platform only
    private fun assertRefused(r: String, s: String, key: String, message: ByteArray = ByteArray(0)) {
        assertFalse(strictEd25519((r + s).unhex(), key.unhex()), "encoding of R=$r S=$s A=$key")
        assertFalse(ed25519Verify((r + s).unhex(), key.unhex(), message), "verification of R=$r S=$s A=$key")
    }

    @Test fun theRfcVectorIsStrict() {
        assertTrue(strictEd25519((R + S).unhex(), PUBLIC_POINT.unhex()))
        assertTrue(ed25519Verify((R + S).unhex(), PUBLIC_POINT.unhex(), ByteArray(0)))
    }

    @Test fun aScalarAtOrAboveTheGroupOrderIsRefused() {
        assertRefused(R, S_PLUS_L, PUBLIC_POINT)
        assertRefused(R, L, PUBLIC_POINT)
        assertRefused(R, "ff".repeat(32), PUBLIC_POINT)
    }

    @Test fun theLargestScalarBelowTheGroupOrderIsStrict() = assertTrue(strictEd25519((R + "ec" + L.drop(2)).unhex(), PUBLIC_POINT.unhex()))

    @Test fun aCommitmentThatIsNotReducedIsRefused() {
        assertRefused(P, S, PUBLIC_POINT)
        assertRefused("ff".repeat(32), S, PUBLIC_POINT)
        assertRefused("ee" + P.drop(2), S, PUBLIC_POINT)
    }

    // why: under the identity as key, R = identity and S = 0 satisfy the equation for every message
    @Test fun aKeyOfSmallOrderDoesNotSignEveryMessage() = assertRefused(IDENTITY, ZERO, IDENTITY, "any message".encodeToByteArray())

    @Test fun everyKeyOfSmallOrderIsRefusedWithEitherSign() {
        val points = listOf(
            ZERO,
            IDENTITY,
            P_MINUS_1,
            "26e8958fc2b227b045c3f489f2ef98f0d5dfac05d3c63339b13802886d53fc05",
            "c7176a703d4dd84fba3c0b760d10670f2a2053fa2c39ccc64ec7fd7792ac037a",
        )
        for (y in points) {
            assertRefused(IDENTITY, ZERO, y)
            val negated = y.unhex().also { it[31] = (it[31].toInt() or 0x80).toByte() }.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
            assertRefused(IDENTITY, ZERO, negated)
        }
    }

    @Test fun aKeyThatIsNotReducedIsRefused() {
        assertRefused(R, S, P)
        assertRefused(R, S, "ff".repeat(32))
    }

    @Test fun aWrongLengthIsNotStrict() {
        assertFalse(strictEd25519((R + S).unhex().copyOf(63), PUBLIC_POINT.unhex()))
        assertFalse(strictEd25519((R + S).unhex().copyOf(65), PUBLIC_POINT.unhex()))
        assertFalse(strictEd25519((R + S).unhex(), PUBLIC_POINT.unhex().copyOf(31)))
        assertFalse(strictEd25519((R + S).unhex(), PUBLIC_POINT.unhex().copyOf(33)))
        assertFalse(strictEd25519(ByteArray(0), ByteArray(0)))
    }
}
