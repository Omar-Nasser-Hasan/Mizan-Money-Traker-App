// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
        assertSameSchemaAsFreshInstall(migrated)
        migrated.close()
    }

    @Test
    fun fullChain13To17EndsWithTheFreshInstallSchema() {
        val migrated =
            migrate(
                "chain-13-17",
                13,
                17,
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
                AppDatabase.MIGRATION_15_16,
                AppDatabase.MIGRATION_16_17,
            )
        assertEquals("NULL,47000", migrated.text("SELECT IFNULL(amountMinor, 'NULL') FROM inbox_drafts ORDER BY id"))
        assertMoneyUnchanged(migrated, unreadAmount = "NULL")
        assertSameSchemaAsFreshInstall(migrated)
        migrated.close()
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

    private fun assertMoneyUnchanged(
        database: SupportSQLiteDatabase,
        unreadAmount: String,
    ) {
        assertEquals(
            "1000,1001,1002,1003,1004,1005,1006,1007",
            database.text("SELECT openingMinor FROM account_buckets ORDER BY openingMinor"),
        )
        assertEquals("5000,5000", database.text("SELECT principalMinor FROM debts ORDER BY id"))
        assertEquals("-250/-250/1,-250/-250/1", database.text("SELECT amountMinor || '/' || baseMinor || '/' || rateToBase FROM entries"))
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
    private fun assertSameSchemaAsFreshInstall(migrated: SupportSQLiteDatabase) {
        val fresh = helper.createDatabase("fresh-17", 17)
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
