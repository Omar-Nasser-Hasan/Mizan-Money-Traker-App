// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.AccountBucketEntity
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.EntryEntity
import app.mizan.data.db.InboxDraftEntity
import app.mizan.data.db.TxnEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.entry.SmsDraft
import app.mizan.domain.entry.SmsDraftKind
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ports.GoldPriceProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class Area2InboxInstrumentedTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    private fun db() =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun repository(database: AppDatabase) =
        MizanRepository(
            database.currencyDao(),
            database,
            database.fxRateDao(),
            database.accountDao(),
            database.referenceDataDao(),
            database.incomeSetupDao(),
            database.inboxDao(),
            database.planningDao(),
            database.ledgerDao(),
            database.assetDao(),
            object : GoldPriceProvider {
                override suspend fun latest() = null
            },
            ApplicationProvider.getApplicationContext(),
            OkHttpClient(),
            Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC),
        )

    private suspend fun seed(database: AppDatabase) {
        database.currencyDao().upsertAll(listOf(CurrencyEntity("EGP", "Pound", "EGP", 2, true)))
        database.accountDao().upsert(AccountEntity("cash", "Cash", "CASH", "#0785DB", "wallet", "EGP", "2026-10-01", true, false, 0))
        database.accountDao().upsertBuckets(listOf(AccountBucketEntity("cash", "EGP", 0)))
    }

    private fun draft(
        id: String,
        raw: String = "Your card was debited. Secret details",
        status: String = "PENDING",
        reference: String? = null,
        kind: String = "EXPENSE",
        occurredAt: Instant = Instant.parse("2026-10-19T12:00:00Z"),
    ) = InboxDraftEntity(
        id,
        "SMS",
        "BM",
        1_250,
        "EGP",
        "Cafe",
        "4417",
        kind,
        reference,
        occurredAt = occurredAt.toEpochMilli(),
        receivedAt = occurredAt.toEpochMilli(),
        rawMessage = raw,
        status = status,
    )

    private fun rawOf(
        database: AppDatabase,
        id: String,
    ): String =
        database.openHelper.readableDatabase.query("SELECT rawMessage FROM inbox_drafts WHERE id = '$id'").use {
            check(it.moveToFirst())
            it.getString(0)
        }

    @Test fun message_text_is_dropped_when_a_draft_is_confirmed_dismissed_or_cancelled_by_a_reversal() =
        runBlocking {
            val database = db()
            try {
                seed(database)
                val repository = repository(database)
                val now = Instant.parse("2026-10-19T12:00:00Z")
                database.inboxDao().insert(draft("confirm"))
                database.inboxDao().insert(draft("reject"))
                database.inboxDao().insert(draft("pending"))
                database.inboxDao().insert(draft("original", reference = "R1"))
                val posting =
                    LedgerService().postExpense(
                        ExpenseRequest("cash", "EGP", 1_250, 2, BigDecimal.ONE, "food", now, LocalDate.parse("2026-10-19")),
                    )

                repository.postInboxDraft("confirm", posting)
                repository.rejectInboxDraft("reject")
                repository.captureInboxDraft(
                    "SMS",
                    SmsDraft(
                        "BM",
                        SmsDraftKind.REVERSAL,
                        1_250,
                        "EGP",
                        "Cafe",
                        "4417",
                        "R1",
                        null,
                        now,
                        "Your Transaction was reversed. Secret reversal text",
                    ),
                )

                assertEquals("", rawOf(database, "confirm"))
                assertEquals("", rawOf(database, "reject"))
                assertEquals("DISMISSED", database.inboxDao().findById("original")?.status)
                assertEquals("", rawOf(database, "original"))
                val reversal = database.inboxDao().findByReference("R1", "original")
                assertEquals("DISMISSED", reversal?.status)
                assertEquals("", reversal?.rawMessage)
                assertEquals("Your card was debited. Secret details", rawOf(database, "pending"))
            } finally {
                database.close()
            }
        }

    @Test fun drafts_handled_before_the_change_lose_their_text_at_startup_and_pending_ones_keep_it() =
        runBlocking {
            val database = db()
            try {
                database.inboxDao().insert(draft("old-confirmed", status = "CONFIRMED"))
                database.inboxDao().insert(draft("old-rejected", status = "REJECTED"))
                database.inboxDao().insert(draft("old-dismissed", status = "DISMISSED"))
                database.inboxDao().insert(draft("waiting"))

                repository(database).blankHandledInboxText()

                listOf("old-confirmed", "old-rejected", "old-dismissed").forEach { assertEquals(it, "", rawOf(database, it)) }
                assertEquals("Your card was debited. Secret details", rawOf(database, "waiting"))
            } finally {
                database.close()
            }
        }

    private suspend fun record(
        database: AppDatabase,
        id: String,
        kind: String,
        bookedAt: Instant,
        minor: Long,
        payee: String? = null,
        deleted: Boolean = false,
    ) {
        database.ledgerDao().insertTransaction(
            TxnEntity(
                id,
                kind,
                bookedAt.toEpochMilli(),
                bookedAt.atZone(cairo).toLocalDate().toString(),
                null,
                payee,
                "",
                "CLEARED",
                "CASH",
                createdAt = 1L,
                updatedAt = 1L,
                deletedAt = if (deleted) 2L else null,
            ),
        )
        database.ledgerDao().insertEntries(listOf(EntryEntity("e-$id", id, "cash", "EGP", minor, "1", minor)))
    }

    @Test fun a_date_only_draft_matches_a_record_on_the_same_cairo_day_and_a_timed_one_only_within_two_minutes() =
        runBlocking {
            val database = db()
            try {
                seed(database)
                database.openHelper.writableDatabase.execSQL("INSERT INTO payees (id, name, archived) VALUES ('cafe', 'Cafe', 0)")
                val repository = repository(database)
                val recordedAt = Instant.parse("2026-10-19T12:00:00Z") // 15:00 in Cairo (UTC+3 in October)
                record(database, "typed", "EXPENSE", recordedAt, -1_250, payee = "cafe")
                val cairoMidnight = LocalDate.parse("2026-10-19").atStartOfDay(cairo).toInstant()

                assertTrue(repository.isPossibleInboxDuplicate(draft("d1", occurredAt = cairoMidnight)))
                assertTrue(repository.isPossibleInboxDuplicate(draft("d2", occurredAt = cairoMidnight).copy(merchant = "CAFE ")))
                assertFalse(repository.isPossibleInboxDuplicate(draft("d3", occurredAt = cairoMidnight).copy(merchant = "Other")))
                assertFalse(repository.isPossibleInboxDuplicate(draft("d4", occurredAt = cairoMidnight).copy(amountMinor = 1_251)))
                assertFalse(repository.isPossibleInboxDuplicate(draft("d5", occurredAt = cairoMidnight.plusSeconds(86_400))))
                assertFalse(repository.isPossibleInboxDuplicate(draft("d6", occurredAt = cairoMidnight.minusSeconds(86_400))))
                assertTrue(repository.isPossibleInboxDuplicate(draft("t1", occurredAt = recordedAt.plusSeconds(90))))
                assertFalse(repository.isPossibleInboxDuplicate(draft("t2", occurredAt = recordedAt.plusSeconds(600))))
            } finally {
                database.close()
            }
        }

    @Test fun the_widget_spend_counts_expense_records_of_the_day_only() =
        runBlocking {
            val database = db()
            try {
                seed(database)
                val repository = repository(database)
                val today = Instant.parse("2026-10-19T09:00:00Z")
                record(database, "lunch", "EXPENSE", today, -12_500)
                record(database, "taxi", "EXPENSE", today.plusSeconds(3_600), -2_500)
                record(database, "pay", "INCOME", today, 900_000)
                record(database, "move", "TRANSFER", today, -50_000)
                record(database, "invest", "INVESTMENT", today, -70_000)
                record(database, "removed", "EXPENSE", today, -9_999, deleted = true)
                record(database, "yesterday", "EXPENSE", today.minusSeconds(86_400), -4_000)

                assertEquals(15_000L, repository.spentOn(LocalDate.parse("2026-10-19")))
                assertEquals(4_000L, repository.spentOn(LocalDate.parse("2026-10-18")))
                assertEquals(0L, repository.spentOn(LocalDate.parse("2026-10-20")))
            } finally {
                database.close()
            }
        }
}
