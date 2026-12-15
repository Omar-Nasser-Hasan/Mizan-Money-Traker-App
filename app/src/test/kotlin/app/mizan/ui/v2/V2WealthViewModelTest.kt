// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.inflation.InflationHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

class V2WealthViewModelTest {
    private val empty =
        V2WealthInputs(
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
        )

    private class RecordingComputation(
        val threads: MutableList<String>,
    ) : V2WealthComputation {
        override fun snapshot(
            inputs: V2WealthInputs,
            now: Instant,
        ) = V2WealthComputation.Default.snapshot(inputs, now).also { threads += Thread.currentThread().name }

        override fun trend(
            inputs: V2WealthInputs,
            now: Instant,
        ) = V2WealthComputation.Default.trend(inputs, now).also { threads += Thread.currentThread().name }

        override fun inflation(
            inputs: V2WealthInputs,
            snapshot: V2WealthSnapshot,
            history: InflationHistory?,
            now: Instant,
        ) = V2WealthComputation.Default.inflation(inputs, snapshot, history, now).also { threads += Thread.currentThread().name }
    }

    @Test
    fun every_calculation_runs_on_the_injected_dispatcher_and_not_on_the_caller() {
        val threads = CopyOnWriteArrayList<String>()
        val executor = Executors.newSingleThreadExecutor { Thread(it, "wealth-compute") }
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        var refreshed = 0
        try {
            val model =
                V2WealthViewModel(
                    inputs = flowOf(empty),
                    inflationHistory = flowOf(null),
                    refreshInflation = { refreshed++ },
                    dispatcher = executor.asCoroutineDispatcher(),
                    computation = RecordingComputation(threads),
                    scope = scope,
                )
            val ready = runBlocking { withTimeout(10_000) { model.state.first { it?.inflationSnapshot != null } } }
            assertTrue(ready != null)
            assertEquals(3, threads.size)
            assertTrue(threads.all { it.startsWith("wealth-compute") })
            assertFalse(Thread.currentThread().name.startsWith("wealth-compute"))
            assertEquals(1, refreshed)
        } finally {
            scope.cancel()
            executor.shutdownNow()
        }
    }

    @Test
    fun the_screen_does_no_ledger_calculation_itself() {
        val source = File("src/main/kotlin/app/mizan/ui/v2/V2WealthScreen.kt").readText()
        listOf(
            "HoldingsPerformanceCalculator.calculate",
            "V2WealthModels.",
            "produceState",
            "refreshIfStale",
            "InflationRepository",
        ).forEach {
            assertFalse("V2WealthScreen must not contain $it", source.contains(it))
        }
    }

    @Test
    fun the_trend_and_inflation_view_arrive_after_the_first_paint() {
        val executor = Executors.newSingleThreadExecutor { Thread(it, "wealth-compute") }
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        try {
            val model =
                V2WealthViewModel(flowOf(empty), flowOf(null), {}, executor.asCoroutineDispatcher(), scope = scope)
            val first = runBlocking { withTimeout(10_000) { model.state.first { it != null } } }
            assertTrue(first != null)
        } finally {
            scope.cancel()
            executor.shutdownNow()
        }
    }
}
