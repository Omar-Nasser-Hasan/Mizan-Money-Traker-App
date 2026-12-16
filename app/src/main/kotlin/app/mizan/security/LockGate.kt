// Copyright (c) 2026 Mizan contributors
package app.mizan.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LockGateState(
    val loaded: Boolean = false,
    val enabled: Boolean = false,
    val locked: Boolean = true,
    val foreground: Boolean = true,
    val timeoutSeconds: Int = 30,
    val prompting: Boolean = false,
    /** The user cancelled or the prompt failed; the locked screen waits for a tap until the app is really left and re-entered. */
    val dismissed: Boolean = false,
) {
    val blocksShell: Boolean get() = !loaded || (enabled && locked)

    /** The system prompt should be shown now, without a tap. */
    val wantsPrompt: Boolean get() = loaded && enabled && locked && foreground && !prompting && !dismissed
}

/** Authentication is process-local and deliberately never restored from saved state. */
class LockGate(
    private val elapsedMillis: () -> Long,
) {
    private val mutableState = MutableStateFlow(LockGateState())
    val state = mutableState.asStateFlow()
    private var backgroundedAt: Long? = null

    fun configure(
        enabled: Boolean,
        timeoutSeconds: Int,
    ) {
        require(timeoutSeconds >= 0)
        val current = state.value
        mutableState.value =
            current.copy(
                loaded = true,
                enabled = enabled,
                timeoutSeconds = timeoutSeconds,
                locked = enabled && (!current.loaded || !current.enabled || current.locked),
            )
    }

    /** The device-credential screen pauses the activity too; that is not leaving the app. */
    fun onBackground() {
        val current = state.value
        if (current.foreground && !current.prompting) backgroundedAt = elapsedMillis()
        mutableState.value = current.copy(foreground = false)
    }

    fun onForeground() {
        val current = state.value
        val leftTheApp = backgroundedAt != null
        val timedOut = backgroundedAt?.let { elapsedMillis() - it >= current.timeoutSeconds.toLong() * 1_000 } ?: false
        mutableState.value =
            current.copy(
                foreground = true,
                locked = current.locked || (current.enabled && timedOut),
                dismissed = current.dismissed && !leftTheApp,
            )
        backgroundedAt = null
    }

    fun promptStarted() {
        mutableState.value = state.value.copy(prompting = true, dismissed = false)
    }

    /** [dismiss] is false when the system withdrew the prompt (the app went to the background), so coming back asks again. */
    fun promptEnded(dismiss: Boolean) {
        mutableState.value = state.value.copy(prompting = false, dismissed = dismiss)
    }

    fun authenticated() {
        if (!state.value.loaded) return
        backgroundedAt = null
        mutableState.value = state.value.copy(locked = false, prompting = false, dismissed = false)
    }
}
