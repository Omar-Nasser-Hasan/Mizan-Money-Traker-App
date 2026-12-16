// Copyright (c) 2026 Mizan contributors
package app.mizan.data.backup

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/** What goes into a backup. Receipts are files, so they are streamed and never held in memory together. */
class BackupParts(
    val database: ByteArray,
    val manifest: String,
    val preferences: ByteArray? = null,
    val attachments: Map<String, File> = emptyMap(),
)

/** What a backup held. Receipts were streamed to files in the staging directory. */
class BackupContents(
    val database: ByteArray,
    val manifest: String,
    val preferences: ByteArray?,
    val attachments: Map<String, File>,
)

/** Encrypts the complete zip payload; no account data is ever written in plaintext outside the private snapshot. */
object BackupCrypto {
    private val VERSION_ONE_HEADER = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private val VERSION_TWO_HEADER = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte(), 'B'.code.toByte(), '2'.code.toByte())
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val ITERATIONS = 600_000
    private const val BUFFER_BYTES = 8192
    private val SAFE_RECEIPT_ID = Regex("[A-Za-z0-9._-]+")

    fun write(
        output: File,
        parts: BackupParts,
        passphrase: CharArray,
    ) {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        val cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, nonce))
            }
        FileOutputStream(output).use { file ->
            file.write(VERSION_TWO_HEADER + ByteBuffer.allocate(Int.SIZE_BYTES).putInt(ITERATIONS).array() + salt + nonce)
            ZipOutputStream(CipherOutputStream(file, cipher)).use { archive ->
                archive.putNextEntry(ZipEntry("database.db"))
                archive.write(parts.database)
                archive.closeEntry()
                archive.putNextEntry(ZipEntry("manifest.json"))
                archive.write(parts.manifest.encodeToByteArray())
                archive.closeEntry()
                parts.preferences?.let {
                    archive.putNextEntry(ZipEntry("preferences.json"))
                    archive.write(it)
                    archive.closeEntry()
                }
                parts.attachments.toSortedMap().forEach { (id, receipt) ->
                    archive.putNextEntry(ZipEntry("attachments/$id"))
                    receipt.inputStream().use { it.copyTo(archive) }
                    archive.closeEntry()
                }
            }
        }
    }

    /**
     * Decrypts [input], streaming receipts into [staging]. The tag is only verified once the whole stream is read, so
     * nothing from a failed read may be used: the caller deletes [staging] on any exception.
     */
    fun read(
        input: File,
        passphrase: CharArray,
        staging: File,
    ): BackupContents {
        FileInputStream(input).use { file ->
            val input = DataInputStream(file)
            val header = input.readExactly(VERSION_TWO_HEADER.size) ?: error("Not a Mizan backup")
            val storedIterations =
                when {
                    header.contentEquals(VERSION_TWO_HEADER) -> {
                        ByteBuffer.wrap(input.readExactly(Int.SIZE_BYTES) ?: error("Backup is truncated")).int
                    }

                    header.contentEquals(VERSION_ONE_HEADER) -> {
                        ITERATIONS
                    }

                    else -> {
                        error("Not a Mizan backup")
                    }
                }
            require(storedIterations >= ITERATIONS) { "Backup uses an unsafe key derivation setting" }
            val salt = input.readExactly(SALT_BYTES) ?: error("Backup is truncated")
            val nonce = input.readExactly(NONCE_BYTES) ?: error("Backup is truncated")
            val cipher =
                Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key(passphrase, salt, storedIterations), GCMParameterSpec(128, nonce))
                }
            var database: ByteArray? = null
            var manifest: String? = null
            var preferences: ByteArray? = null
            val attachments = mutableMapOf<String, File>()
            val decrypted = CipherInputStream(file, cipher)
            ZipInputStream(decrypted).use { archive ->
                generateSequence { archive.nextEntry }.forEach { entry ->
                    when {
                        entry.name == "database.db" -> {
                            database = archive.readBytes()
                        }

                        entry.name == "manifest.json" -> {
                            manifest = archive.readBytes().decodeToString()
                        }

                        entry.name == "preferences.json" -> {
                            preferences = archive.readBytes()
                        }

                        entry.name.startsWith("attachments/") -> {
                            val id = entry.name.removePrefix("attachments/")
                            require(SAFE_RECEIPT_ID.matches(id) && id != "." && id != "..") { "Backup receipt name is invalid" }
                            staging.mkdirs()
                            val target = File(staging, id)
                            FileOutputStream(target).use { archive.copyTo(it) }
                            attachments[id] = target
                        }
                    }
                }
                // The authentication tag sits after the last byte: reading to the end is what verifies the backup.
                val buffer = ByteArray(BUFFER_BYTES)
                while (decrypted.read(buffer) >= 0) Unit
            }
            return BackupContents(
                requireNotNull(database) { "Backup database is missing" },
                requireNotNull(manifest) { "Backup manifest is missing" },
                preferences,
                attachments,
            )
        }
    }

    /** Reads exactly [count] bytes, or returns null when the stream ends first (readNBytes needs API 33). */
    private fun DataInputStream.readExactly(count: Int): ByteArray? {
        val bytes = ByteArray(count)
        return try {
            readFully(bytes)
            bytes
        } catch (_: EOFException) {
            null
        }
    }

    private fun key(
        passphrase: CharArray,
        salt: ByteArray,
        keyIterations: Int = ITERATIONS,
    ) = SecretKeyFactory
        .getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(passphrase, salt, keyIterations, 256))
        .encoded
        .let { javax.crypto.spec.SecretKeySpec(it, "AES") }
}
