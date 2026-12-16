// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.data.backup.BackupArchive
import app.mizan.data.backup.BackupCrypto
import app.mizan.data.backup.BackupParts
import app.mizan.data.backup.BackupRestoreRolledBackException
import app.mizan.data.backup.BackupTooNewException
import app.mizan.data.db.AppDatabase
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Restore safety: a newer backup is refused untouched, a failure puts the old data back, a missing receipt is reported. */
@RunWith(AndroidJUnit4::class)
class Area2RestoreInstrumentedTest {
    private val name = "mizan-restore-${UUID.randomUUID()}.db"
    private val passphrase = "restore safety passphrase".toCharArray()
    private lateinit var privateFiles: File
    private lateinit var context: ContextWrapper
    private lateinit var database: AppDatabase

    @Before fun setUp() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        privateFiles = File(base.cacheDir, "area2-restore-${UUID.randomUUID()}").also { it.mkdirs() }
        context =
            object : ContextWrapper(base) {
                override fun getFilesDir(): File = privateFiles
            }
        database = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        seed(database)
    }

    @After fun tearDown() {
        runCatching { database.close() }
        context.deleteDatabase(name)
        privateFiles.deleteRecursively()
    }

    private fun seed(database: AppDatabase) {
        val receipt = File(privateFiles, "attachments/receipt").also { it.parentFile?.mkdirs() }
        receipt.writeBytes(byteArrayOf(1, 2, 3, 4))
        val db = database.openHelper.writableDatabase
        db.execSQL("INSERT INTO currencies VALUES ('EGP','Egyptian pound','E',2,1)")
        db.execSQL("INSERT INTO accounts VALUES ('account','Cash','CASH','#111111','wallet','EGP','2026-10-16',1,0,0,NULL,NULL,NULL,1)")
        db.execSQL("INSERT INTO categories VALUES ('category',NULL,'Food','tag','#111111','EXPENSE',0,0,0,0)")
        db.execSQL(
            "INSERT INTO transactions VALUES ('txn','EXPENSE',1,'2026-10-16','category',NULL,'note','CLEARED','CASH',NULL,NULL,NULL,1,1,NULL,0,NULL,NULL)",
        )
        db.execSQL("INSERT INTO entries VALUES ('entry','txn','account','EGP',-100,'1',-100)")
        db.execSQL("INSERT INTO attachments VALUES ('receipt','txn','${receipt.toURI()}','image/jpeg')")
    }

    private fun count(
        database: AppDatabase,
        table: String,
    ): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    private fun backupWithManifest(edit: (String) -> String): File {
        val made = BackupArchive(context, database, name).create(passphrase).file
        val contents = BackupCrypto.read(made, passphrase, File(context.cacheDir, "read-${UUID.randomUUID()}"))
        return File(privateFiles, "edited.mzbak").also {
            BackupCrypto.write(
                it,
                BackupParts(contents.database, edit(contents.manifest), contents.preferences, contents.attachments),
                passphrase,
            )
        }
    }

    private fun preRestoreCopies(): List<File> =
        context
            .getDatabasePath(name)
            .parentFile
            .listFiles { f -> f.name.startsWith("mizan-before-restore-") }
            .orEmpty()
            .toList() +
            privateFiles.listFiles { f -> f.name.startsWith("attachments-before-restore-") }.orEmpty().toList()

    @Test fun a_newer_backup_is_refused_before_any_file_is_touched() {
        val newer = backupWithManifest { it.replace(Regex("\"schemaVersion\":\\d+"), "\"schemaVersion\":9999") }
        val before = context.getDatabasePath(name).length()
        val copiesBefore = preRestoreCopies()

        assertThrows(BackupTooNewException::class.java) { BackupArchive(context, database, name).restore(newer, passphrase) }

        assertThrows(BackupTooNewException::class.java) { BackupArchive(context, database, name).preview(newer, passphrase) }
        assertEquals(1, count(database, "transactions"))
        assertTrue(database.isOpen)
        assertEquals(before, context.getDatabasePath(name).length())
        assertEquals(copiesBefore, preRestoreCopies())
        assertTrue(File(privateFiles, "attachments/receipt").exists())
    }

    @Test fun a_failure_after_the_database_was_replaced_puts_the_previous_data_back() {
        val made = BackupArchive(context, database, name).create(passphrase).file
        database.openHelper.writableDatabase.execSQL("DELETE FROM attachments")
        database.openHelper.writableDatabase.execSQL("DELETE FROM entries")
        database.openHelper.writableDatabase.execSQL("DELETE FROM transactions")
        File(privateFiles, "attachments/receipt").delete()
        File(privateFiles, "attachments/marker").writeBytes(byteArrayOf(9))

        // Preferences are applied last; failing there must undo the database and the receipts as well.
        assertThrows(BackupRestoreRolledBackException::class.java) {
            BackupArchive(context, database, name).restore(made, passphrase) { error("preferences could not be written") }
        }

        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            assertEquals("the previous (emptied) database is back, not the restored one", 0, count(reopened, "transactions"))
        } finally {
            reopened.close()
        }
        assertTrue(File(privateFiles, "attachments/marker").exists())
        assertFalse(File(privateFiles, "attachments/receipt").exists())
    }

    @Test fun a_successful_restore_keeps_safety_copies_until_they_are_deleted_after_the_first_launch() {
        val made = BackupArchive(context, database, name).create(passphrase).file
        var applied = false

        BackupArchive(context, database, name).restore(made, passphrase) { applied = true }

        assertTrue(applied)
        assertTrue(preRestoreCopies().isNotEmpty())
        BackupArchive.deletePreRestoreCopies(context)
        assertTrue(preRestoreCopies().isEmpty())
    }

    @Test fun a_receipt_that_cannot_be_read_is_skipped_and_reported_not_fatal() {
        File(privateFiles, "attachments/receipt").delete()

        val result = BackupArchive(context, database, name).create(passphrase)

        assertEquals(listOf("receipt"), result.skippedReceipts)
        val preview = BackupArchive(context, database, name).preview(result.file, passphrase)
        assertEquals(0, preview.attachmentCount)
        assertEquals(1, preview.rowCounts["transactions"])
    }

    @Test fun receipts_are_restored_byte_for_byte() {
        val made = BackupArchive(context, database, name).create(passphrase).file
        File(privateFiles, "attachments/receipt").delete()

        BackupArchive(context, database, name).restore(made, passphrase)

        assertArrayEquals(byteArrayOf(1, 2, 3, 4), File(privateFiles, "attachments/receipt").readBytes())
    }
}
