// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.data.backup.BACKUP_TABLES
import app.mizan.data.backup.BackupArchive
import app.mizan.data.db.AppDatabase
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** Proves an encrypted restore survives a wipe with every persisted table unchanged. */
@RunWith(AndroidJUnit4::class)
class BackupArchiveInstrumentedTest {
    @Test
    fun backup_wipe_restore_preserves_every_table_and_receipt() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val privateFiles = File(base.cacheDir, "p13-backup-${java.util.UUID.randomUUID()}").also { it.mkdirs() }
        val context =
            object : android.content.ContextWrapper(base) {
                override fun getFilesDir(): File = privateFiles
            }
        context.deleteDatabase(DATABASE_NAME)
        File(context.filesDir, "attachments").deleteRecursively()
        val database = Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME).allowMainThreadQueries().build()
        try {
            seedEveryTable(database, context)
            val before = tableHashes(database)
            val receipt = File(context.filesDir, "attachments/attachment").readBytes()
            val prefs =
                app.mizan.data.backup.PreferenceBackup.encode(
                    androidx.datastore.preferences.core.preferencesOf(
                        androidx.datastore.preferences.core
                            .booleanPreferencesKey("hide_amounts") to true,
                    ),
                )
            val archive = BackupArchive(context, database, DATABASE_NAME).create(PASSPHRASE, prefs).file
            val staging = File(context.cacheDir, "p13-read-${java.util.UUID.randomUUID()}")
            val payload =
                app.mizan.data.backup.BackupCrypto
                    .read(archive, PASSPHRASE, staging)
            assertArrayEquals(prefs, payload.preferences)
            verifyExports(database, context)
            val counts = BackupArchive(context, database, DATABASE_NAME).preview(archive, PASSPHRASE).rowCounts
            NEW_TABLES.forEach { table -> assertEquals(table, 1, counts[table]) }
            assertRejectsWrongRowCounts(database, context, payload)
            wipeEveryTable(database)
            assertEquals(0, rowCount(database, "transactions"))

            BackupArchive(context, database, DATABASE_NAME).restore(archive, PASSPHRASE)
            val restored = Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME).allowMainThreadQueries().build()
            try {
                assertEquals(before, tableHashes(restored))
                assertArrayEquals(receipt, File(context.filesDir, "attachments/attachment").readBytes())
            } finally {
                restored.close()
            }
        } finally {
            context.deleteDatabase(DATABASE_NAME)
            privateFiles.deleteRecursively()
        }
    }

    /** A table added to the schema but left out of the backup counts must fail here, not silently skip verification. */
    @Test
    fun backup_counts_cover_every_table_of_the_database() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "mizan-table-list-${java.util.UUID.randomUUID()}.db"
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        try {
            val actual =
                database.openHelper.readableDatabase
                    .query(
                        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite\\_%' ESCAPE '\\' " +
                            "AND name NOT LIKE 'room\\_%' ESCAPE '\\' AND name != 'android_metadata'",
                    ).use { cursor -> generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList() }
            assertEquals(actual.sorted(), BACKUP_TABLES.sorted())
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    /** A manifest that disagrees with its database must not replace the current data. */
    private fun assertRejectsWrongRowCounts(
        database: AppDatabase,
        context: android.content.Context,
        payload: app.mizan.data.backup.BackupContents,
    ) {
        val wrong = payload.manifest.replace("\"tracker_effects\":1", "\"tracker_effects\":2")
        org.junit.Assert.assertNotEquals(payload.manifest, wrong)
        val tampered = File(context.filesDir, "tampered.mzbak")
        app.mizan.data.backup.BackupCrypto.write(
            tampered,
            app.mizan.data.backup
                .BackupParts(payload.database, wrong, payload.preferences, payload.attachments),
            PASSPHRASE,
        )
        val failure =
            org.junit.Assert.assertThrows(IllegalStateException::class.java) {
                BackupArchive(context, database, DATABASE_NAME).restore(tampered, PASSPHRASE)
            }
        assertEquals("Backup row counts do not match", failure.message)
        assertEquals(1, rowCount(database, "transactions"))
    }

    private fun verifyExports(
        database: AppDatabase,
        context: android.content.Context,
    ) = kotlinx.coroutines.runBlocking {
        val rows = database.ledgerDao().exportRows()
        val csv =
            app.mizan.data.io.CsvExport
                .records(rows)
                .decodeToString()
        org.junit.Assert.assertTrue(csv.startsWith("\uFEFFtransactionId"))
        rows.forEach { row -> org.junit.Assert.assertTrue(csv.contains("\"${row.entryId}\"")) }
        val workbook =
            app.mizan.data.io.XlsxExport
                .records(rows)
        val entries = mutableMapOf<String, String>()
        java.util.zip.ZipInputStream(workbook.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entries[it.name] = zip.readBytes().decodeToString() }
        }
        org.junit.Assert.assertTrue(entries.containsKey("xl/workbook.xml"))
        assertEquals(rows.size + 1, Regex("<row ").findAll(entries.getValue("xl/worksheets/sheet1.xml")).count())
        val pdf = File(context.filesDir, "export.pdf")
        app.mizan.data.io.PdfExport
            .records(pdf, rows)
        android.os.ParcelFileDescriptor.open(pdf, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            android.graphics.pdf
                .PdfRenderer(descriptor)
                .use { renderer -> org.junit.Assert.assertTrue(renderer.pageCount > 0) }
        }
    }

    private fun seedEveryTable(
        database: AppDatabase,
        context: android.content.Context,
    ) {
        val receipt = File(context.filesDir, "attachments/attachment").also { it.parentFile?.mkdirs() }
        receipt.writeBytes(byteArrayOf(1, 2, 3, 4))
        val db = database.openHelper.writableDatabase
        db.execSQL("INSERT INTO currencies VALUES ('EGP','Egyptian pound','E',2,1)")
        db.execSQL("INSERT INTO fx_rates VALUES ('2026-10-16','EGP','1','manual',1)")
        db.execSQL("INSERT INTO accounts VALUES ('account','Cash','CASH','#111111','wallet','EGP','2026-10-16',1,0,0,NULL,NULL,NULL,1)")
        db.execSQL("INSERT INTO account_buckets VALUES ('account','EGP',10000)")
        db.execSQL("INSERT INTO categories VALUES ('category',NULL,'Food','tag','#111111','EXPENSE',0,0,0,0)")
        db.execSQL("INSERT INTO labels VALUES ('label','Home','#111111',0)")
        db.execSQL("INSERT INTO payees VALUES ('payee','Market',0)")
        db.execSQL("INSERT INTO income_sources VALUES ('source','Salary','template','category',0)")
        db.execSQL("INSERT INTO split_templates VALUES ('template','Default','account',0)")
        db.execSQL("INSERT INTO split_lines VALUES ('line','template','account','PERCENT',10000,0)")
        db.execSQL(
            "INSERT INTO record_templates VALUES ('record-template','Coffee','EXPENSE','account','EGP',100,'category','payee','note',NULL,NULL,0)",
        )
        db.execSQL(
            "INSERT INTO budgets VALUES ('budget','Food','CATEGORY','category','MONTHLY',NULL,NULL,10000,'NONE','80,100',0,'2026-10-01')",
        )
        db.execSQL(
            "INSERT INTO planned_payments VALUES ('planned','EXPENSE','Rent','category','account',NULL,'EGP',1000,'payee','CASH','MONTHLY',1,'2026-10-01',NULL,1,0,1)",
        )
        db.execSQL("INSERT INTO planned_occurrences VALUES ('planned','2026-10-16','PENDING',NULL)")
        db.execSQL(
            "INSERT INTO debts VALUES ('debt','Alex','LEND','EGP','account',1000,'2026-10-16','2026-11-16','note','ACTIVE','BANK_TRANSFER')",
        )
        db.execSQL("INSERT INTO budget_alerts VALUES ('budget','2026-10-01',80,1)")
        db.execSQL(
            "INSERT INTO transactions VALUES ('txn','EXPENSE',1,'2026-10-16','category','payee','note','CLEARED','CASH','planned','debt',NULL,1,1,NULL,1,NULL,'2026-10-16')",
        )
        db.execSQL("INSERT INTO entries VALUES ('entry','txn','account','EGP',-100,'1',-100)")
        db.execSQL("INSERT INTO attachments VALUES ('attachment','txn','${receipt.toURI()}','image/jpeg')")
        db.execSQL("INSERT INTO record_labels VALUES ('txn','label')")
        db.execSQL("INSERT INTO payment_source_balances VALUES ('EGP',700,-800,900)")
        db.execSQL("INSERT INTO tracker_effects VALUES ('txn','EGP',-100,0,0)")
        db.execSQL("INSERT INTO assets VALUES ('asset','Gold','GOLD','21K','EGP','g','0',0,1,1,'BAR','DERIVED')")
        db.execSQL("INSERT INTO asset_transactions VALUES ('lot','asset','BUY','2026-10-16','1','100',0,10000,'txn','note',NULL)")
        db.execSQL("INSERT INTO price_snapshots VALUES ('asset:EGP','asset','100','EGP',1,'manual',1)")
        db.execSQL("INSERT INTO goals VALUES ('goal','Emergency',100000,NULL,'star','#111111','ACTIVE',1)")
        db.execSQL("INSERT INTO goal_links VALUES ('goal','account','asset',50)")
        db.execSQL("INSERT INTO goal_contributions VALUES ('contribution','goal','2026-10-16',5000,'note')")
        db.execSQL(
            "INSERT INTO inbox_drafts (id, source, sender, amountMinor, currency, kind, occurredAt, receivedAt, rawMessage, status) " +
                "VALUES ('draft','SMS','bank',NULL,'EGP','EXPENSE',1,1,'raw','PENDING')",
        )
    }

    private fun wipeEveryTable(database: AppDatabase) {
        val db = database.openHelper.writableDatabase
        TABLES.reversed().forEach { db.execSQL("DELETE FROM $it") }
    }

    private fun tableHashes(database: AppDatabase): Map<String, String> =
        TABLES.associateWith { table ->
            val text =
                database.openHelper.readableDatabase.query("SELECT * FROM $table ORDER BY rowid").use { cursor ->
                    buildString {
                        while (cursor.moveToNext()) {
                            repeat(cursor.columnCount) { column -> append(cursor.getString(column)).append('|') }
                            append('\n')
                        }
                    }
                }
            MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
        }

    private fun rowCount(
        database: AppDatabase,
        table: String,
    ): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private companion object {
        const val DATABASE_NAME = "mizan-backup-test.db"
        val PASSPHRASE = "test backup passphrase".toCharArray()
        val NEW_TABLES =
            listOf(
                "payment_source_balances",
                "tracker_effects",
                "inbox_drafts",
                "assets",
                "asset_transactions",
                "price_snapshots",
                "goals",
                "goal_links",
                "goal_contributions",
            )
        val TABLES =
            listOf(
                "currencies",
                "fx_rates",
                "accounts",
                "account_buckets",
                "categories",
                "labels",
                "payees",
                "income_sources",
                "split_templates",
                "split_lines",
                "record_templates",
                "budgets",
                "planned_payments",
                "planned_occurrences",
                "debts",
                "budget_alerts",
                "transactions",
                "entries",
                "attachments",
                "record_labels",
                "payment_source_balances",
                "tracker_effects",
                "inbox_drafts",
                "assets",
                "asset_transactions",
                "price_snapshots",
                "goals",
                "goal_links",
                "goal_contributions",
            )
    }
}
