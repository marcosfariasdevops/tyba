package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BackupVectorTest {
    // why: built outside this code with Python (argon2-cffi hash_secret_raw, Argon2id v1.3, then cryptography AESGCM) following the container
    // format of BackupCrypto before #719 changed its ByteBuffer use: password "correct horse battery", salt 00..0f, nonce 64..6f, iterations 1,
    // memory 32 KiB, lanes 4 (the lowest the bounds check takes), header as AES-GCM associated data, plaintext "tyba backup vector".
    private val vector = (
        "545942412d454e430101000000010000002004000102030405060708090a0b0c0d0e0f6465666768696a6b6c6d6e6f" +
            "35abdc91e62a0cc9740b72282cde3aac9190784683e929ff3b35dab3012b5ab93f1a"
        ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun decryptsAFileSealedByAnotherImplementation() {
        assertEquals("tyba backup vector", decryptBackup(vector, "correct horse battery").decodeToString())
    }

    // why: the file that the iOS simulator job opens (iosApp's AccountsProof.kt), at the cost every platform uses, made the same way
    @Test fun aWholeBackupMadeElsewhereOpensAtTheDefaultCost() = runTest {
        val backup = Base64.decode(
            "VFlCQS1FTkMBAQAAAAMAAQAABAABAgMEBQYHCAkKCwwNDg9kZWZnaGlqa2xtbm9Osh8JphkmnuB8F0JUvWL816U4MGhxfRhhuByXVSTQMrjYcsLok4CCcR/a/ExLlqM1mjc5YBf9Havm" +
                "6aIPWlrG+XEAo/4anh+NXGi7EvYna6EC21pc7FUlbwXyYrE3E53xCoOFilc=",
        )
        assertEquals(1796L, testGraph().backup.previewRestore(backup, "correct horse battery").createdAtMillis)
    }

    @Test fun aWrongPasswordOrAChangedSaltByteFailsAuthentication() {
        assertFailsWith<WrongBackupPassword> { decryptBackup(vector, "correct horse batterz") }
        // why: header layout is magic 0-7, version 8, KDF id 9, iterations 10-13, memory 14-17, lanes 18, salt 19-34, nonce 35-46
        val tampered = vector.copyOf().also { it[19] = (it[19] + 1).toByte() }
        assertFailsWith<WrongBackupPassword> { decryptBackup(tampered, "correct horse battery") }
    }

    @Test fun aHeaderWithIterationsOutOfBoundsIsRejectedBeforeTheKeyIsDerived() {
        val tampered = vector.copyOf().also { it[10] = 2 }
        assertFailsWith<BackupRejected> { decryptBackup(tampered, "correct horse battery") }
    }
}
