// Copyright (c) 2026 Mizan contributors
package app.mizan.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupCryptoTest {
    @get:Rule val folder = TemporaryFolder()

    private fun write(
        passphrase: String = "correct horse",
        receipts: Map<String, ByteArray> = emptyMap(),
    ): File {
        val files = receipts.mapValues { (id, bytes) -> folder.newFile("src-$id").also { it.writeBytes(bytes) } }
        return folder.newFile().also {
            BackupCrypto.write(
                it,
                BackupParts("database".encodeToByteArray(), "{\"sha256\":\"abc\"}", attachments = files),
                passphrase.toCharArray(),
            )
        }
    }

    @Test fun encrypted_backup_round_trips_with_streamed_receipts() {
        val big = ByteArray(3_000_000) { (it % 251).toByte() }
        val encrypted = write(receipts = mapOf("receipt-1" to "image bytes".encodeToByteArray(), "receipt-2" to big))
        val staging = folder.newFolder()
        val restored = BackupCrypto.read(encrypted, "correct horse".toCharArray(), staging)
        assertArrayEquals("database".encodeToByteArray(), restored.database)
        assertEquals("{\"sha256\":\"abc\"}", restored.manifest)
        assertArrayEquals("image bytes".encodeToByteArray(), restored.attachments.getValue("receipt-1").readBytes())
        assertArrayEquals(big, restored.attachments.getValue("receipt-2").readBytes())
    }

    @Test fun preferences_travel_in_the_archive() {
        val file = folder.newFile()
        BackupCrypto.write(file, BackupParts(byteArrayOf(1), "{}", preferences = "prefs".encodeToByteArray()), "one".toCharArray())
        assertArrayEquals("prefs".encodeToByteArray(), BackupCrypto.read(file, "one".toCharArray(), folder.newFolder()).preferences)
    }

    @Test(expected = Exception::class)
    fun wrong_passphrase_fails_without_payload() {
        BackupCrypto.read(write("one"), "two".toCharArray(), folder.newFolder())
    }

    @Test fun corrupted_backup_fails_without_payload() {
        val encrypted = write("one")
        val bytes = encrypted.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        encrypted.writeBytes(bytes)
        val failed = runCatching { BackupCrypto.read(encrypted, "one".toCharArray(), folder.newFolder()) }.isFailure
        assertTrue("a flipped last byte must fail the authentication tag", failed)
    }
}
