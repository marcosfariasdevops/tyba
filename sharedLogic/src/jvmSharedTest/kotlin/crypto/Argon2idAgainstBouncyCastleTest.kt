package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals

// why: iOS derives with argon2id and the other platforms with Bouncy Castle, and a backup of one must open on the other
class Argon2idAgainstBouncyCastleTest {
    @Test fun bothDeriveTheSameKeys() {
        val random = Random(1796)
        repeat(40) {
            val lanes = random.nextInt(1, 6)
            val cost = Argon2Cost(random.nextInt(1, 4), random.nextInt(8 * lanes, 8 * lanes + 700), lanes)
            val password = "pâsswörd 密码 ".repeat(random.nextInt(0, 15))
            val salt = random.nextBytes(random.nextInt(8, 40))
            val size = random.nextInt(4, 200)
            assertContentEquals(
                argon2idKey(password, salt, cost.iterations, cost.memoryKiB, cost.lanes, size),
                argon2id(password.encodeToByteArray(), salt, cost, size),
                "iterations ${cost.iterations}, memory ${cost.memoryKiB}, lanes $lanes, size $size, password ${password.length}",
            )
        }
    }
}
