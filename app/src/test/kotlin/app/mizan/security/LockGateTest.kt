// Copyright (c) 2026 Mizan contributors
package app.mizan.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockGateTest {
    @Test fun cold_start_and_process_death_require_authentication() {
        val gate = LockGate { 0L }
        assertTrue(gate.state.value.blocksShell)
        gate.configure(true, 30)
        assertTrue(gate.state.value.blocksShell)
        gate.authenticated()
        assertFalse(gate.state.value.blocksShell)
        gate.configure(true, 60)
        assertFalse(gate.state.value.blocksShell)
        val recreated = LockGate { 0L }
        recreated.configure(true, 60)
        assertTrue(recreated.state.value.blocksShell)
    }

    @Test fun timeout_boundary_locks_at_exactly_thirty_seconds() {
        var now = 0L
        val gate = LockGate { now }
        gate.configure(true, 30)
        gate.authenticated()
        gate.onBackground()
        now = 29_999
        gate.onForeground()
        assertFalse(gate.state.value.blocksShell)
        gate.onBackground()
        now += 30_000
        gate.onForeground()
        assertTrue(gate.state.value.blocksShell)
    }

    @Test fun disabled_lock_and_immediate_lock_follow_settings() {
        val gate = LockGate { 0L }
        gate.configure(false, 0)
        gate.onBackground()
        gate.onForeground()
        assertFalse(gate.state.value.blocksShell)
        gate.configure(true, 0)
        assertTrue(gate.state.value.blocksShell)
        gate.authenticated()
        gate.onBackground()
        gate.onForeground()
        assertTrue(gate.state.value.blocksShell)
        gate.configure(false, 0)
        assertFalse(gate.state.value.blocksShell)
    }

    @Test fun device_pin_success_during_background_does_not_relock_on_resume() {
        var now = 0L
        val gate = LockGate { now }
        gate.configure(true, 0)
        gate.onBackground()
        now = 60_000
        gate.authenticated()
        gate.onForeground()
        assertFalse(gate.state.value.blocksShell)
    }

    @Test fun prompt_is_wanted_on_cold_start_and_after_a_timed_out_return_without_a_tap() {
        var now = 0L
        val gate = LockGate { now }
        assertFalse(gate.state.value.wantsPrompt)
        gate.configure(true, 30)
        assertTrue(gate.state.value.wantsPrompt)
        gate.promptStarted()
        assertFalse(gate.state.value.wantsPrompt)
        gate.authenticated()
        assertFalse(gate.state.value.wantsPrompt)
        gate.onBackground()
        now += 30_000
        gate.onForeground()
        assertTrue(gate.state.value.wantsPrompt)
    }

    @Test fun cancel_keeps_the_app_locked_and_does_not_ask_again_in_a_loop() {
        val gate = LockGate { 0L }
        gate.configure(true, 30)
        gate.promptStarted()
        gate.promptEnded(dismiss = true)
        assertTrue(gate.state.value.blocksShell)
        assertFalse(gate.state.value.wantsPrompt)
        gate.onBackground()
        gate.onForeground()
        assertTrue(gate.state.value.blocksShell)
        assertTrue(gate.state.value.wantsPrompt)
    }

    @Test fun the_device_credential_screen_pausing_the_activity_does_not_restart_the_prompt() {
        var now = 0L
        val gate = LockGate { now }
        gate.configure(true, 0)
        gate.promptStarted()
        gate.onBackground()
        now = 5_000
        gate.onForeground()
        assertFalse(gate.state.value.wantsPrompt)
        gate.promptEnded(dismiss = true)
        gate.onBackground()
        gate.onForeground()
        assertTrue(gate.state.value.wantsPrompt)
    }

    @Test fun a_prompt_withdrawn_by_the_system_is_asked_again_on_return() {
        val gate = LockGate { 0L }
        gate.configure(true, 30)
        gate.promptStarted()
        gate.onBackground()
        gate.promptEnded(dismiss = false)
        gate.onForeground()
        assertTrue(gate.state.value.wantsPrompt)
    }
}
