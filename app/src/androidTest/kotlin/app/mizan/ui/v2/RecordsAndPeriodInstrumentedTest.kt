// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.ui.v2.theme.MizanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class RecordsAndPeriodInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun this_month_in_the_period_sheet_stays_a_rolling_month() {
        var applied: PeriodState? = null
        compose.setContent {
            MizanTheme {
                V2PeriodSelectorSheet(PeriodState(PeriodKind.YEAR), emptyList(), emptySet(), { period, _ -> applied = period }, {})
            }
        }
        compose.onNodeWithText("This month").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.waitForIdle()
        assertEquals(PeriodState(PeriodKind.MONTH), applied)
    }

    @Test
    fun a_day_header_scrolls_away_with_its_records_instead_of_staying_pinned() {
        P15RoomFixture().use { fixture ->
            val db = fixture.database
            val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
            val label = DateTimeFormatter.ofPattern("EEE, d MMM")
            runBlocking {
                fixture.repository.seedReferenceData()
                fixture.repository.saveAccount(
                    name = "Records cash",
                    type = "CASH",
                    color = "#0785DB",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 100_000,
                )
                val account =
                    fixture.repository
                        .activeAccounts()
                        .single()
                        .id
                db.runInTransaction {
                    val sql = db.openHelper.writableDatabase
                    val txn =
                        sql.compileStatement(
                            "INSERT INTO transactions (id,kind,bookedAt,bookedDate,categoryId,note,status,paymentType,createdAt,updatedAt) VALUES (?,'EXPENSE',1,?,'groceries','','CLEARED','CASH',1,1)",
                        )
                    val entry = sql.compileStatement("INSERT INTO entries VALUES (?,?,?,'EGP',-1,'1',-1)")
                    txn.use { t ->
                        entry.use { e ->
                            repeat(120) { index ->
                                val id = "rec-$index"
                                t.bindString(1, id)
                                t.bindString(2, today.toString())
                                t.executeInsert()
                                e.bindString(1, "rec-entry-$index")
                                e.bindString(2, id)
                                e.bindString(3, account)
                                e.executeInsert()
                            }
                            t.bindString(1, "rec-old")
                            t.bindString(2, today.minusDays(40).toString())
                            t.executeInsert()
                            e.bindString(1, "rec-entry-old")
                            e.bindString(2, "rec-old")
                            e.bindString(3, account)
                            e.executeInsert()
                        }
                    }
                }
            }
            compose.setContent {
                MizanTheme { V2RecordsScreen(fixture.repository, PeriodState(PeriodKind.ALL), null, false, {}, {}, {}, {}, {}, {}, {}) }
            }
            val newestHeader = today.format(label)
            compose.waitUntil(20_000) { compose.onAllNodesWithText(newestHeader, substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(60)
            compose.waitForIdle()
            assertEquals(0, compose.onAllNodesWithText(newestHeader, substring = true).fetchSemanticsNodes().size)
        }
    }
}
