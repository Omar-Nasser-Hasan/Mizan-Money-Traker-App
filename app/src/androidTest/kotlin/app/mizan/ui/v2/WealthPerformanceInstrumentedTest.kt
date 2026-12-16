// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.ui.v2.theme.MizanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Emulator-only timing of the Wealth screen on a large ledger. Opt in with `-e wealthPerf true`. */
@RunWith(AndroidJUnit4::class)
class WealthPerformanceInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private var shown by mutableStateOf(false)

    @Test fun wealth_screen_on_a_20k_ledger() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wealthPerf") == "true")
        val report = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "wealth-performance.txt")
        P15RoomFixture().use { fixture ->
            val repository = fixture.repository
            val db = fixture.database
            val today = LocalDate.now(ZoneId.of("Africa/Cairo")).toString()
            runBlocking {
                repository.seedReferenceData()
                repository.saveAccount(
                    name = "Performance cash",
                    type = "CASH",
                    color = "#0785DB",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 100_000,
                )
                val account = repository.activeAccounts().single().id
                db.runInTransaction {
                    val sql = db.openHelper.writableDatabase
                    val txn =
                        sql.compileStatement(
                            "INSERT INTO transactions (id,kind,bookedAt,bookedDate,categoryId,note,status,paymentType,createdAt,updatedAt) VALUES (?,'EXPENSE',1,?,'groceries','','CLEARED','CASH',1,1)",
                        )
                    val entry = sql.compileStatement("INSERT INTO entries VALUES (?,?,?,'EGP',-1,'1',-1)")
                    txn.use { t ->
                        entry.use { e ->
                            repeat(20_000) { index ->
                                val id = "wealth-perf-$index"
                                t.bindString(1, id)
                                t.bindString(2, LocalDate.parse(today).minusDays((index % 900).toLong()).toString())
                                t.executeInsert()
                                e.bindString(1, "wealth-entry-$index")
                                e.bindString(2, id)
                                e.bindString(3, account)
                                e.executeInsert()
                            }
                        }
                    }
                }
            }
            val gaps = java.util.Collections.synchronizedList(mutableListOf<Long>())
            val handler = Handler(Looper.getMainLooper())
            val running =
                java.util.concurrent.atomic
                    .AtomicBoolean(false)
            val stop =
                java.util.concurrent.atomic
                    .AtomicBoolean(false)
            // A worker thread posts to the main thread every 5 ms; how late each message runs is how long the main thread was busy.
            Thread {
                while (!stop.get()) {
                    if (running.get()) {
                        val posted = SystemClock.elapsedRealtime()
                        handler.post { gaps += SystemClock.elapsedRealtime() - posted }
                    }
                    Thread.sleep(5)
                }
            }.apply {
                isDaemon = true
                start()
            }
            compose.setContent {
                MizanTheme { if (shown) WealthUnderTest(fixture.repository) }
            }
            val lines = mutableListOf<String>()
            repeat(3) { run ->
                gaps.clear()
                running.set(true)
                val start = SystemClock.elapsedRealtime()
                compose.runOnUiThread { shown = true }
                compose.waitUntil(120_000) { compose.onAllNodesWithText("NET WORTH").fetchSemanticsNodes().isNotEmpty() }
                compose.waitUntil(
                    120_000,
                ) { compose.onAllNodesWithText("Net worth trend", substring = true).fetchSemanticsNodes().isNotEmpty() }
                compose.waitForIdle()
                val elapsed = SystemClock.elapsedRealtime() - start
                running.set(false)
                val longest = gaps.maxOrNull() ?: 0L
                val over = gaps.count { it > 100 }
                lines += "run ${run + 1}: content ready in $elapsed ms, longest main-thread gap $longest ms, gaps over 100 ms: $over"
                compose.runOnIdle { shown = false }
                compose.waitForIdle()
            }
            report.writeText("Emulator only, not a phone budget.\n" + lines.joinToString("\n") + "\n")
            android.util.Log.i("WealthPerf", report.readText())
            stop.set(true)
        }
    }
}

@androidx.compose.runtime.Composable
@Suppress("ktlint:standard:function-naming")
private fun WealthUnderTest(repository: app.mizan.data.repository.MizanRepository) {
    V2WealthScreen(rememberWealthViewModel(repository), false, {}, {}, {})
}
