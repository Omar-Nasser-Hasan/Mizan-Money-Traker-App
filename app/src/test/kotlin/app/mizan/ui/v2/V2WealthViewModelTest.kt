// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.inflation.InflationHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
            ensureActive: () -> Unit,
        ) = V2WealthComputation.Default.snapshot(inputs, now, ensureActive).also { threads += Thread.currentThread().name }

        override fun trend(
            inputs: V2WealthInputs,
            now: Instant,
            ensureActive: () -> Unit,
        ) = V2WealthComputation.Default.trend(inputs, now, ensureActive).also { threads += Thread.currentThread().name }

        override fun inflation(
            inputs: V2WealthInputs,
            snapshot: V2WealthSnapshot,
            history: InflationHistory?,
            now: Instant,
            ensureActive: () -> Unit,
        ) = V2WealthComputation.Default.inflation(inputs, snapshot, history, now, ensureActive).also {
            threads +=
                Thread.currentThread().name
        }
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

    private class ThrowingComputation : V2WealthComputation {
        override fun snapshot(
            inputs: V2WealthInputs,
            now: Instant,
            ensureActive: () -> Unit,
        ): V2WealthSnapshot = error("broken history")

        override fun trend(
            inputs: V2WealthInputs,
            now: Instant,
            ensureActive: () -> Unit,
        ) = error("unused")

        override fun inflation(
            inputs: V2WealthInputs,
            snapshot: V2WealthSnapshot,
            history: InflationHistory?,
            now: Instant,
            ensureActive: () -> Unit,
        ) = error("unused")
    }

    @Test
    fun a_failing_calculation_shows_the_failed_state_instead_of_crashing() {
        val executor = Executors.newSingleThreadExecutor { Thread(it, "wealth-compute") }
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        try {
            val model =
                V2WealthViewModel(flowOf(empty), flowOf(null), {}, executor.asCoroutineDispatcher(), ThrowingComputation(), scope)
            val collector = scope.launch { model.state.collect { } }
            val failed = runBlocking { withTimeout(10_000) { model.failed.first { it } } }
            assertTrue(failed)
            assertEquals(null, model.state.value)
            collector.cancel()
        } finally {
            scope.cancel()
            executor.shutdownNow()
        }
    }

    @Test
    fun a_newer_ledger_change_cancels_a_calculation_that_is_still_running() {
        val executor = Executors.newFixedThreadPool(2) { Thread(it, "wealth-compute") }
        val scopeExecutor = Executors.newSingleThreadExecutor { Thread(it, "wealth-scope") }
        val scope = CoroutineScope(SupervisorJob() + scopeExecutor.asCoroutineDispatcher())
        val started = java.util.concurrent.CountDownLatch(1)
        val cancelled =
            java.util.concurrent.atomic
                .AtomicBoolean(false)
        val calls =
            java.util.concurrent.atomic
                .AtomicInteger(0)
        val slow =
            object : V2WealthComputation {
                override fun snapshot(
                    inputs: V2WealthInputs,
                    now: Instant,
                    ensureActive: () -> Unit,
                ): V2WealthSnapshot {
                    if (calls.incrementAndGet() == 1) {
                        started.countDown()
                        try {
                            while (true) {
                                ensureActive()
                                Thread.sleep(5)
                            }
                        } catch (stop: kotlinx.coroutines.CancellationException) {
                            cancelled.set(true)
                            throw stop
                        }
                    }
                    return V2WealthComputation.Default.snapshot(inputs, now, ensureActive)
                }

                override fun trend(
                    inputs: V2WealthInputs,
                    now: Instant,
                    ensureActive: () -> Unit,
                ) = V2WealthComputation.Default.trend(inputs, now, ensureActive)

                override fun inflation(
                    inputs: V2WealthInputs,
                    snapshot: V2WealthSnapshot,
                    history: InflationHistory?,
                    now: Instant,
                    ensureActive: () -> Unit,
                ) = V2WealthComputation.Default.inflation(inputs, snapshot, history, now, ensureActive)
            }
        try {
            val ledger = kotlinx.coroutines.flow.MutableStateFlow(empty)
            val model =
                V2WealthViewModel(ledger, kotlinx.coroutines.flow.MutableStateFlow(null), {}, executor.asCoroutineDispatcher(), slow, scope)
            val collector = scope.launch { model.state.collect { } }
            assertTrue(started.await(10, java.util.concurrent.TimeUnit.SECONDS))
            ledger.value =
                empty.copy(
                    currencies =
                        listOf(
                            app.mizan.data.db
                                .CurrencyEntity("EGP", "Egyptian pound", "E£", 2, true),
                        ),
                )
            runBlocking { withTimeout(10_000) { model.state.first { it?.inflationSnapshot != null } } }
            assertTrue("the first calculation should have been cancelled mid-way", cancelled.get())
            collector.cancel()
        } finally {
            scope.cancel()
            executor.shutdownNow()
            scopeExecutor.shutdownNow()
        }
    }

    @Test
    fun an_equal_ledger_emission_does_not_restart_the_calculation() {
        val executor = Executors.newSingleThreadExecutor { Thread(it, "wealth-compute") }
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        val snapshots =
            java.util.concurrent.atomic
                .AtomicInteger(0)
        val counting =
            object : V2WealthComputation {
                override fun snapshot(
                    inputs: V2WealthInputs,
                    now: Instant,
                    ensureActive: () -> Unit,
                ): V2WealthSnapshot {
                    snapshots.incrementAndGet()
                    return V2WealthComputation.Default.snapshot(inputs, now, ensureActive)
                }

                override fun trend(
                    inputs: V2WealthInputs,
                    now: Instant,
                    ensureActive: () -> Unit,
                ) = V2WealthComputation.Default.trend(inputs, now, ensureActive)

                override fun inflation(
                    inputs: V2WealthInputs,
                    snapshot: V2WealthSnapshot,
                    history: InflationHistory?,
                    now: Instant,
                    ensureActive: () -> Unit,
                ) = V2WealthComputation.Default.inflation(inputs, snapshot, history, now, ensureActive)
            }
        try {
            val model =
                V2WealthViewModel(
                    kotlinx.coroutines.flow.flowOf(empty, empty.copy(), empty.copy()),
                    flowOf(null),
                    {},
                    executor.asCoroutineDispatcher(),
                    counting,
                    scope,
                )
            runBlocking { withTimeout(10_000) { model.state.first { it?.inflationSnapshot != null } } }
            assertEquals(1, snapshots.get())
        } finally {
            scope.cancel()
            executor.shutdownNow()
        }
    }
}
