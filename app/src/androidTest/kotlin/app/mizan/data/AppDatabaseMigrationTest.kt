// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:max-line-length")

package app.mizan.data

import androidx.room.Room
import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.data.backup.BackupArchive
import app.mizan.data.backup.BackupCrypto
import app.mizan.data.backup.BackupParts
import app.mizan.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Every production schema upgrade must be executed against its previous exported schema. */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @Test
    fun migratesMarkerDatabaseToCurrentSchema() {
        val databaseName = "migration-test"
        helper.createDatabase(databaseName, 1).apply {
            execSQL("INSERT INTO schema_marker (id) VALUES (1)")
            close()
        }
        helper.runMigrationsAndValidate(databaseName, 3, true, AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).close()
    }

    @Test
    fun migratesLedgerSchemaToIncomeSetupSchema() {
        val databaseName = "migration-v2-test"
        helper.createDatabase(databaseName, 2).apply {
            execSQL(
                "INSERT INTO categories (id, parentId, name, icon, color, kind, isDebtService, excludeFromForecast, archived, sortOrder) VALUES ('cat', NULL, 'Category', 'tag', '#000000', 'EXPENSE', 0, 0, 0, 0)",
            )
            close()
        }
        helper.runMigrationsAndValidate(databaseName, 3, true, AppDatabase.MIGRATION_2_3).close()
    }

    @Test
    fun migratesIncomeSetupSchemaToPlanningSchema() {
        val databaseName = "migration-v3-test"
        helper.createDatabase(databaseName, 3).close()
        helper.runMigrationsAndValidate(databaseName, 4, true, AppDatabase.MIGRATION_3_4).close()
    }

    @Test
    fun migratesPlanningSchemaToBudgetAlertSchema() {
        val databaseName = "migration-v4-test"
        helper.createDatabase(databaseName, 4).close()
        helper.runMigrationsAndValidate(databaseName, 5, true, AppDatabase.MIGRATION_4_5).close()
    }

    @Test
    fun migratesBudgetAlertSchemaToDebtAccountSchema() {
        val databaseName = "migration-v5-test"
        helper.createDatabase(databaseName, 5).close()
        helper.runMigrationsAndValidate(databaseName, 6, true, AppDatabase.MIGRATION_5_6).close()
    }

    @Test
    fun migratesDebtAccountSchemaToAssetsSchema() {
        val databaseName = "migration-v6-test"
        helper.createDatabase(databaseName, 6).close()
        helper.runMigrationsAndValidate(databaseName, 7, true, AppDatabase.MIGRATION_6_7).close()
    }

    @Test
    fun migratesAssetsSchemaToGoalsSchema() {
        val databaseName = "migration-v7-test"
        helper.createDatabase(databaseName, 7).close()
        helper.runMigrationsAndValidate(databaseName, 8, true, AppDatabase.MIGRATION_7_8).close()
    }

    @Test
    fun migratesGoalsSchemaToInboxSchema() {
        val databaseName = "migration-v8-test"
        helper.createDatabase(databaseName, 8).close()
        helper.runMigrationsAndValidate(databaseName, 9, true, AppDatabase.MIGRATION_8_9).close()
    }

    @Test
    fun migratesInboxSchemaToParsedInboxSchema() {
        val databaseName = "migration-v9-test"
        helper.createDatabase(databaseName, 9).close()
        helper
            .runMigrationsAndValidate(databaseName, 11, true, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11)
            .close()
    }

    @Test
    fun repairsParsedInboxIndexForExistingVersionTenDatabases() {
        val databaseName = "migration-v10-test"
        helper.createDatabase(databaseName, 10).close()
        helper.runMigrationsAndValidate(databaseName, 11, true, AppDatabase.MIGRATION_10_11).close()
    }

    @Test
    fun addsHoldingMetadataToExistingAssets() {
        val databaseName = "migration-v11-test"
        helper.createDatabase(databaseName, 11).apply {
            execSQL(
                "INSERT INTO assets " +
                    "(id, name, type, symbolOrKarats, quoteCurrency, unit, resaleDeductionPct, archived, createdAt, updatedAt) " +
                    "VALUES ('legacy', 'Legacy holding', 'STOCK', 'COMI', 'EGP', 'share', '0', 0, 1, 1)",
            )
            close()
        }
        val migrated = helper.runMigrationsAndValidate(databaseName, 12, true, AppDatabase.MIGRATION_11_12)
        migrated.query("SELECT goldForm, priceMode FROM assets WHERE id = 'legacy'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertEquals("MANUAL", cursor.getString(1))
        }
        migrated.close()
    }

    @Test
    fun addsIndependentPaymentSourceBalances() {
        val databaseName = "migration-v12-test"
        helper.createDatabase(databaseName, 12).close()
        val migrated = helper.runMigrationsAndValidate(databaseName, 13, true, AppDatabase.MIGRATION_12_13)
        migrated.query("SELECT cashMinor, bankMinor, creditOwedMinor FROM payment_source_balances").use { cursor ->
            assertEquals(false, cursor.moveToFirst())
        }
        migrated.close()
    }

    @Test
    fun addsExplicitCashBankCardReconciliationScopeWithoutChangingAccountTypes() {
        val databaseName = "migration-v13-test"
        helper.createDatabase(databaseName, 13).apply {
            execSQL(
                "INSERT INTO accounts (id, name, type, color, icon, defaultCurrency, openingDate, includeInTotals, archived, sortOrder, creditLimitMinor, statementDay, dueDay) VALUES ('cash', 'Wallet', 'CASH', '#000000', 'wallet', 'EGP', '2026-10-26', 1, 0, 0, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO accounts (id, name, type, color, icon, defaultCurrency, openingDate, includeInTotals, archived, sortOrder, creditLimitMinor, statementDay, dueDay) VALUES ('investment', 'Portfolio', 'INVESTMENT', '#000000', 'wallet', 'EGP', '2026-10-26', 1, 0, 1, NULL, NULL, NULL)",
            )
            close()
        }
        val migrated =
            helper.runMigrationsAndValidate(databaseName, 15, true, AppDatabase.MIGRATION_13_14, AppDatabase.MIGRATION_14_15)
        migrated.query("SELECT includeInSourceReconciliation FROM accounts WHERE id = 'cash'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        migrated.query("SELECT includeInSourceReconciliation FROM accounts WHERE id = 'investment'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.query("PRAGMA table_info(transactions)").use { cursor ->
            val columns = mutableSetOf<String>()
            while (cursor.moveToNext()) columns += cursor.getString(1)
            assertTrue("isCardPayment" in columns)
        }
        migrated.close()
    }

    @Test
    fun addsDebtPaymentSourceWithoutReclassifyingExistingDebts() {
        val databaseName = "migration-v15-debt-source-test"
        helper.createDatabase(databaseName, 15).apply {
            execSQL(
                "INSERT INTO debts (id, person, direction, currency, accountId, principalMinor, openedAt, dueDate, note, status) " +
                    "VALUES ('legacy', 'Nadia', 'LENT', 'EGP', 'wallet', 1000, '2026-11-01', NULL, '', 'ACTIVE')",
            )
            close()
        }
        val migrated = helper.runMigrationsAndValidate(databaseName, 16, true, AppDatabase.MIGRATION_15_16)
        migrated.query("SELECT paymentType, paymentSourceTracked FROM debts WHERE id = 'legacy'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("CASH", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
        }
        migrated.close()
    }

    @Test
    fun step13To14OptsInTheReconciledAccountTypesOnly() {
        val migrated = migrate("step-13-14", 13, 14, AppDatabase.MIGRATION_13_14)
        assertEquals(
            "BANK=1,CASH=1,CREDIT_CARD=1,EWALLET=1,INVESTMENT=0,OTHER=0,SAVINGS=1",
            migrated.text("SELECT type || '=' || includeInSourceReconciliation FROM accounts WHERE includeInTotals = 1 ORDER BY type"),
        )
        assertEquals("0", migrated.text("SELECT includeInSourceReconciliation FROM accounts WHERE id = 'excluded'"))
        assertMoneyUnchanged(migrated, unreadAmount = "0")
        migrated.close()
    }

    @Test
    fun step14To15AddsTheCardPaymentFlagToExistingRecords() {
        val migrated = migrate("step-14-15", 14, 15, AppDatabase.MIGRATION_14_15)
        assertEquals("0,0", migrated.text("SELECT isCardPayment FROM transactions ORDER BY id"))
        assertMoneyUnchanged(migrated, unreadAmount = "0")
        migrated.close()
    }

    @Test
    fun step15To16DefaultsExistingDebtsToCash() {
        val migrated = migrate("step-15-16", 15, 16, AppDatabase.MIGRATION_15_16)
        assertEquals("CASH/0,CASH/0", migrated.text("SELECT paymentType || '/' || paymentSourceTracked FROM debts ORDER BY id"))
        assertMoneyUnchanged(migrated, unreadAmount = "0")
        migrated.close()
    }

    @Test
    fun step16To17NullsUnreadDraftsAndLeavesOldRecordsUntracked() {
        val migrated = migrate("step-16-17", 16, 17, AppDatabase.MIGRATION_16_17)
        assertEquals("NULL,47000", migrated.text("SELECT IFNULL(amountMinor, 'NULL') FROM inbox_drafts ORDER BY id"))
        assertEquals("0", migrated.text("SELECT COUNT(*) FROM tracker_effects"))
        assertEquals("CASH,CASH", migrated.text("SELECT paymentType FROM debts ORDER BY id"))
        assertMoneyUnchanged(migrated, unreadAmount = "NULL")
        assertSameSchemaAsFreshInstall(migrated, 17)
        migrated.close()
    }

    @Test
    fun step17To18BackfillsBudgetStartDatesAndHidesReplacedOriginals() {
        val migrated = migrateWithBackfillRows("step-17-18", 17, 18, AppDatabase.MIGRATION_17_18)
        assertBackfills(migrated)
        assertMoneyUnchanged(migrated, unreadAmount = "0")
        assertSameSchemaAsFreshInstall(migrated, 18)
        migrated.close()
    }

    @Test
    fun fullChain13To19EndsWithTheFreshInstallSchema() {
        val migrated =
            migrateWithBackfillRows(
                "chain-13-19",
                13,
                19,
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
                AppDatabase.MIGRATION_15_16,
                AppDatabase.MIGRATION_16_17,
                AppDatabase.MIGRATION_17_18,
                AppDatabase.MIGRATION_18_19,
            )
        assertBackfills(migrated)
        assertEquals("NULL,47000", migrated.text("SELECT IFNULL(amountMinor, 'NULL') FROM inbox_drafts ORDER BY id"))
        assertMoneyUnchanged(migrated, unreadAmount = "NULL")
        assertSameSchemaAsFreshInstall(migrated, 19)
        migrated.close()
    }

    @Test
    fun step18To19MakesEveryExistingBalanceAndEffectEgpWithoutChangingAmounts() {
        val name = "step-18-19"
        helper.createDatabase(name, 18).apply {
            listOf("t1", "t2", "t3").forEach { id ->
                execSQL(
                    "INSERT INTO transactions (id, kind, bookedAt, bookedDate, note, status, paymentType, createdAt, updatedAt) " +
                        "VALUES ('$id', 'EXPENSE', 1, '2026-11-01', '', 'CLEARED', 'CASH', 1, 1)",
                )
            }
            execSQL(
                "INSERT INTO tracker_effects (txnId, cashMinor, bankMinor, creditOwedMinor) VALUES ('t1', -250, 0, 0), ('t2', 0, -300, 120), ('t3', 0, 0, 0)",
            )
            execSQL("INSERT INTO payment_source_balances (id, cashMinor, bankMinor, creditOwedMinor) VALUES ('manual', 700, -800, 900)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(name, 19, true, AppDatabase.MIGRATION_18_19)

        assertEquals(
            "EGP/700/-800/900",
            migrated.text("SELECT currency || '/' || cashMinor || '/' || bankMinor || '/' || creditOwedMinor FROM payment_source_balances"),
        )
        assertEquals(
            "t1/EGP/-250/0/0,t2/EGP/0/-300/120,t3/EGP/0/0/0",
            migrated.text(
                "SELECT txnId || '/' || currency || '/' || cashMinor || '/' || bankMinor || '/' || creditOwedMinor FROM tracker_effects ORDER BY txnId",
            ),
        )
        assertSameSchemaAsFreshInstall(migrated, 19)
        migrated.close()
    }

    @Test
    fun step18To19WithNoTrackerFiguresLeavesNoRows() {
        val name = "step-18-19-empty"
        helper.createDatabase(name, 18).close()

        val migrated = helper.runMigrationsAndValidate(name, 19, true, AppDatabase.MIGRATION_18_19)

        assertEquals("0", migrated.text("SELECT COUNT(*) FROM payment_source_balances"))
        assertEquals("0", migrated.text("SELECT COUNT(*) FROM tracker_effects"))
        migrated.close()
    }

    /** What 17 to 18 does to the rows [seed] writes. */
    private fun assertBackfills(migrated: SupportSQLiteDatabase) {
        val today =
            java.time.LocalDate
                .now(java.time.ZoneId.of("Africa/Cairo"))
                .toString()
        assertEquals(
            "all=2026-08-01,cat=2026-09-01,week=2026-08-15,acct=2026-08-01,none=$today,once=2026-10-05",
            migrated.text("SELECT id || '=' || createdAt FROM budgets ORDER BY rowid"),
        )
        assertEquals(
            "t1=NULL,old=new,lonely=NULL,otherKind=NULL",
            migrated.text(
                "SELECT id || '=' || IFNULL(replacedById, 'NULL') FROM transactions WHERE id IN ('old','lonely','otherKind','t1') ORDER BY rowid",
            ),
        )
        assertEquals("NULL", migrated.text("SELECT IFNULL(plannedDueDate, 'NULL') FROM transactions WHERE id = 'new'"))
    }

    @Test
    fun restoringABackupMadeByVersion13MigratesIntoTheCurrentSchema() = restoreOldBackup(13)

    @Test
    fun restoringABackupMadeByVersion17MigratesIntoTheCurrentSchema() = restoreOldBackup(17)

    @Test
    fun restoringABackupMadeByVersion18MigratesItsTrackerIntoEgpRows() = restoreOldBackup(18)

    /** A backup is a snapshot of the whole database file, so the restored file is opened through the real migration list. */
    private fun restoreOldBackup(version: Int) {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val privateFiles = File(base.cacheDir, "restore-$version-${java.util.UUID.randomUUID()}").also { it.mkdirs() }
        val context =
            object : android.content.ContextWrapper(base) {
                override fun getFilesDir(): File = privateFiles
            }
        val name = "restore-from-$version.db"
        context.deleteDatabase(name)
        helper.createDatabase("old-$version", version).apply {
            seed()
            if (version < 18) seedBackfillRows()
            if (version >= 17) {
                execSQL("INSERT INTO tracker_effects (txnId, cashMinor, bankMinor, creditOwedMinor) VALUES ('t1', -250, 0, 0)")
            }
            close()
        }
        val oldFile = base.getDatabasePath("old-$version")
        val bytes = oldFile.readBytes()
        val counts =
            android.database.sqlite.SQLiteDatabase
                .openDatabase(
                    oldFile.path,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
                ).use { old ->
                    listOf("accounts", "transactions", "entries", "budgets").associateWith { table ->
                        old.rawQuery("SELECT COUNT(*) FROM $table", null).use {
                            it.moveToFirst()
                            it.getInt(0)
                        }
                    }
                }
        val hash =
            java.security.MessageDigest
                .getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
        val manifest =
            "{\"schemaVersion\":$version,\"createdAt\":\"${java.time.Instant.now()}\",\"databaseSha256\":\"$hash\"," +
                "\"databaseBytes\":${bytes.size},\"rowCounts\":{${counts.entries.joinToString(",") { "\"${it.key}\":${it.value}" }}}}"
        val passphrase = "restore-test".toCharArray()
        val archive =
            File(
                privateFiles,
                "old.mzbak",
            ).also { BackupCrypto.write(it, BackupParts(bytes, manifest), passphrase) }
        val current =
            Room
                .databaseBuilder(
                    context,
                    AppDatabase::class.java,
                    name,
                ).addMigrations(*AppDatabase.MIGRATIONS)
                .allowMainThreadQueries()
                .build()
        current.openHelper.writableDatabase
        BackupArchive(context, current, name).restore(archive, passphrase)
        val restored =
            Room
                .databaseBuilder(
                    context,
                    AppDatabase::class.java,
                    name,
                ).addMigrations(*AppDatabase.MIGRATIONS)
                .allowMainThreadQueries()
                .build()
        try {
            val database = restored.openHelper.writableDatabase
            assertEquals(19, database.version)
            if (version < 18) assertBackfills(database)
            assertEquals(
                "EGP/700/-800/900",
                database.text(
                    "SELECT currency || '/' || cashMinor || '/' || bankMinor || '/' || creditOwedMinor FROM payment_source_balances",
                ),
            )
            if (version >= 17) {
                assertEquals(
                    "t1/EGP/-250/0/0",
                    database.text(
                        "SELECT txnId || '/' || currency || '/' || cashMinor || '/' || bankMinor || '/' || creditOwedMinor FROM tracker_effects",
                    ),
                )
            }
            assertEquals("8", database.text("SELECT COUNT(*) FROM accounts"))
            assertEquals(
                "1000,1001,1002,1003,1004,1005,1006,1007",
                database.text("SELECT openingMinor FROM account_buckets ORDER BY openingMinor"),
            )
        } finally {
            restored.close()
            context.deleteDatabase(name)
            base.deleteDatabase("old-$version")
        }
    }

    private fun migrate(
        name: String,
        from: Int,
        to: Int,
        vararg migrations: Migration,
    ): SupportSQLiteDatabase {
        helper.createDatabase(name, from).apply {
            seed()
            close()
        }
        return helper.runMigrationsAndValidate(name, to, true, *migrations)
    }

    private fun migrateWithBackfillRows(
        name: String,
        from: Int,
        to: Int,
        vararg migrations: Migration,
    ): SupportSQLiteDatabase {
        helper.createDatabase(name, from).apply {
            seed()
            seedBackfillRows()
            close()
        }
        return helper.runMigrationsAndValidate(name, to, true, *migrations)
    }

    /** Named columns only, so the same rows fit every schema from 13 to 16. */
    private fun SupportSQLiteDatabase.seed() {
        listOf("CASH", "BANK", "EWALLET", "SAVINGS", "CREDIT_CARD", "INVESTMENT", "OTHER", "excluded").forEachIndexed { index, id ->
            val type = if (id == "excluded") "BANK" else id
            execSQL(
                "INSERT INTO accounts (id, name, type, color, icon, defaultCurrency, openingDate, includeInTotals, archived, sortOrder) " +
                    "VALUES ('$id', '$id', '$type', '#000000', 'wallet', 'EGP', '2026-10-26', ${if (id == "excluded") 0 else 1}, 0, $index)",
            )
            execSQL("INSERT INTO account_buckets (accountId, currency, openingMinor) VALUES ('$id', 'EGP', ${1000 + index})")
        }
        listOf("d1" to "LENT", "d2" to "BORROWED").forEach { (id, direction) ->
            execSQL(
                "INSERT INTO debts (id, person, direction, currency, accountId, principalMinor, openedAt, dueDate, note, status) " +
                    "VALUES ('$id', 'Nadia', '$direction', 'EGP', 'CASH', 5000, '2026-11-01', NULL, '', 'ACTIVE')",
            )
        }
        listOf("t1" to "EXPENSE", "t2" to "DEBT_LEND").forEach { (id, kind) ->
            execSQL(
                "INSERT INTO transactions (id, kind, bookedAt, bookedDate, note, status, paymentType, createdAt, updatedAt) " +
                    "VALUES ('$id', '$kind', 1, '2026-11-01', '', 'CLEARED', 'CASH', 1, 1)",
            )
            execSQL(
                "INSERT INTO entries (id, txnId, accountId, currency, amountMinor, rateToBase, baseMinor) " +
                    "VALUES ('e$id', '$id', 'CASH', 'EGP', -250, '1', -250)",
            )
        }
        execSQL("INSERT INTO payment_source_balances (id, cashMinor, bankMinor, creditOwedMinor) VALUES ('manual', 700, -800, 900)")
        listOf("unread" to 0, "z-read" to 47_000).forEach { (id, amount) ->
            execSQL(
                "INSERT INTO inbox_drafts (id, source, sender, amountMinor, currency, kind, balanceMinor, occurredAt, receivedAt, " +
                    "rawMessage, status) VALUES ('$id', 'SMS', 'bank', $amount, 'EGP', 'EXPENSE', 2299085, 1, 1, 'raw', 'PENDING')",
            )
        }
    }

    /** Budgets and an edited record, so the 17 to 18 backfills have something to work on. */
    private fun SupportSQLiteDatabase.seedBackfillRows() {
        execSQL(
            "INSERT INTO categories (id, parentId, name, icon, color, kind, isDebtService, excludeFromForecast, archived, sortOrder) VALUES ('food', NULL, 'Food', 'x', '#000000', 'EXPENSE', 0, 0, 0, 0)",
        )
        // Expenses that place each budget: one on a category, one on the bank account, one the cash account.
        listOf(Triple("cat-exp", "2026-09-17", "food" to "CASH"), Triple("bank-exp", "2026-08-20", null to "BANK")).forEach { (id, date, place) ->
            execSQL(
                "INSERT INTO transactions (id, kind, bookedAt, bookedDate, categoryId, note, status, paymentType, createdAt, updatedAt) " +
                    "VALUES ('$id', 'EXPENSE', 1, '$date', ${place.first?.let { "'$it'" } ?: "NULL"}, '', 'CLEARED', 'CASH', 1, 1)",
            )
            execSQL(
                "INSERT INTO entries (id, txnId, accountId, currency, amountMinor, rateToBase, baseMinor) " +
                    "VALUES ('e$id', '$id', '${place.second}', 'EGP', -100, '1', -100)",
            )
        }
        listOf(
            "all" to "'ALL', '', 'MONTHLY', NULL, NULL",
            "cat" to "'CATEGORY', 'food', 'MONTHLY', NULL, NULL",
            "week" to "'ALL', '', 'WEEKLY', NULL, NULL",
            "acct" to "'ACCOUNT', 'BANK', 'MONTHLY', NULL, NULL",
            "none" to "'CATEGORY', 'missing', 'MONTHLY', NULL, NULL",
            "once" to "'ALL', '', 'ONE_TIME', '2026-10-05', '2026-10-31'",
        ).forEach { (id, shape) ->
            execSQL(
                "INSERT INTO budgets (id, name, scope, scopeIds, period, startDate, endDate, limitMinor, rollover, alertPcts, archived) " +
                    "VALUES ('$id', '$id', $shape, 10000, 'UNDER', '80,100', 0)",
            )
        }
        // An edit leaves its original deleted within moments of the replacement being created.
        listOf(
            Triple("old", "EXPENSE", 10_000L to 1L),
            Triple("lonely", "EXPENSE", 1_000_000L to 1L),
            Triple("otherKind", "INCOME", 10_000L to 1L),
        ).forEach { (id, kind, times) ->
            execSQL(
                "INSERT INTO transactions (id, kind, bookedAt, bookedDate, note, status, paymentType, createdAt, updatedAt, deletedAt) " +
                    "VALUES ('$id', '$kind', 1, '2026-11-01', '', 'CLEARED', 'CASH', ${times.second}, 1, ${times.first})",
            )
        }
        execSQL(
            "INSERT INTO transactions (id, kind, bookedAt, bookedDate, note, status, paymentType, createdAt, updatedAt) " +
                "VALUES ('new', 'EXPENSE', 1, '2026-11-01', '', 'CLEARED', 'CASH', 12000, 12000)",
        )
    }

    private fun assertMoneyUnchanged(
        database: SupportSQLiteDatabase,
        unreadAmount: String,
    ) {
        assertEquals(
            "1000,1001,1002,1003,1004,1005,1006,1007",
            database.text("SELECT openingMinor FROM account_buckets ORDER BY openingMinor"),
        )
        assertEquals("5000,5000", database.text("SELECT principalMinor FROM debts ORDER BY id"))
        assertEquals(
            "-250/-250/1,-250/-250/1",
            database.text("SELECT amountMinor || '/' || baseMinor || '/' || rateToBase FROM entries WHERE txnId IN ('t1', 't2')"),
        )
        assertEquals(
            "700/-800/900",
            database.text("SELECT cashMinor || '/' || bankMinor || '/' || creditOwedMinor FROM payment_source_balances"),
        )
        assertEquals(
            "$unreadAmount/2299085,47000/2299085",
            database.text("SELECT IFNULL(amountMinor, 'NULL') || '/' || balanceMinor FROM inbox_drafts ORDER BY id"),
        )
    }

    /** Room only validates declared defaults, so columns, indices and foreign keys are compared directly. */
    private fun assertSameSchemaAsFreshInstall(
        migrated: SupportSQLiteDatabase,
        version: Int,
    ) {
        val fresh = helper.createDatabase("fresh-$version", version)
        assertEquals(describe(fresh), describe(migrated))
        fresh.close()
    }

    private fun describe(database: SupportSQLiteDatabase): String {
        val tables =
            database
                .text(
                    "SELECT name FROM sqlite_master WHERE type = 'table' " +
                        "AND name NOT IN ('room_master_table', 'android_metadata', 'sqlite_sequence') ORDER BY name",
                ).split(',')
        return tables.joinToString("\n") { table ->
            val columns = database.rows("PRAGMA table_info($table)", "name", "type", "notnull", "dflt_value", "pk").sorted()
            val indices =
                database
                    .rows("PRAGMA index_list($table)", "name", "unique")
                    .sorted()
                    .map { index -> "$index:" + database.rows("PRAGMA index_info(${index.substringBefore('|')})", "name") }
            val foreignKeys = database.rows("PRAGMA foreign_key_list($table)", "table", "from", "to", "on_delete")
            "$table $columns $indices $foreignKeys"
        }
    }

    private fun SupportSQLiteDatabase.rows(
        sql: String,
        vararg names: String,
    ): List<String> =
        query(sql).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(names.joinToString("|") { cursor.getString(cursor.getColumnIndexOrThrow(it)).orEmpty() })
            }
        }

    private fun SupportSQLiteDatabase.text(sql: String): String =
        query(sql).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }.joinToString(",")
        }
}
