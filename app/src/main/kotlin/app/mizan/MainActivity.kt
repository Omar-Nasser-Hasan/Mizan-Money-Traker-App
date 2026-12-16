// Copyright (c) 2026 Mizan contributors
package app.mizan

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.mizan.data.inflation.InflationRepository
import app.mizan.data.repository.MizanRepository
import app.mizan.quick.EXTRA_QUICK_ACTION
import app.mizan.security.AppLock
import app.mizan.security.StartupSettings
import app.mizan.ui.v2.Skeleton
import app.mizan.ui.v2.V2OnboardingFlow
import app.mizan.ui.v2.V2PrivacyGate
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanTheme
import app.mizan.ui.v2.theme.MizanThemeMode
import app.mizan.ui.v2.v2MizanApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var repository: MizanRepository

    @Inject lateinit var inflationRepository: InflationRepository
    private lateinit var appLock: AppLock
    private val startup = MutableStateFlow<StartupSettings?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appLock = AppLock(this, mainExecutor)
        lifecycleScope.launch {
            repository
                .observeStartupSettings()
                .collect { settings ->
                    // Restore closes Room; retain the backup screen until its immediate process restart.
                    if (repository.restoreInProgress.value) return@collect
                    if (settings.secureScreens) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    appLock.configure(settings.lockEnabled, settings.timeout)
                    startup.value = settings
                }
        }
        lifecycleScope.launch {
            // Driven by state, because the lock settings arrive after onResume.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                appLock.state.collect { if (it.wantsPrompt) appLock.unlock() }
            }
        }
        setContent {
            val preferences by repository.settings.snapshots.collectAsStateWithLifecycle(
                app.mizan.data.settings
                    .SettingsSnapshot(),
            )
            val appearance = preferences[app.mizan.data.settings.SettingText.APPEARANCE]
            val themeMode =
                MizanThemeMode
                    .valueOf(appearance)
            val restoring by repository.restoreInProgress.collectAsStateWithLifecycle()
            val settings by startup.collectAsStateWithLifecycle()
            val lock by appLock.state.collectAsStateWithLifecycle()
            val message by appLock.message.collectAsStateWithLifecycle()
            val savedContent = rememberSaveableStateHolder()
            MizanTheme(themeMode) {
                if (settings == null || !lock.loaded) {
                    Box(Modifier.fillMaxSize().background(Mizan.colors.bg)) { Skeleton() }
                } else {
                    V2PrivacyGate(
                        lock.blocksShell,
                        lock.timeoutSeconds,
                        { appLock.unlock() },
                        { appLock.unlock(true) },
                        message,
                        lock.prompting,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            savedContent.SaveableStateProvider(if (settings!!.completed) "shell" else "setup") {
                                when {
                                    !settings!!.completed -> {
                                        V2OnboardingFlow(repository)
                                    }

                                    else -> {
                                        app.mizan.ui.v2.ProvideCurrencyDecimals(repository) {
                                            v2MizanApp(
                                                repository = repository,
                                                quickAction = intent.getStringExtra(EXTRA_QUICK_ACTION),
                                                inflationRepository = inflationRepository,
                                            )
                                        }
                                    }
                                }
                            }
                            // Keep in-flight pickers alive during the grace period while Recents sees an opaque curtain.
                            if (!lock.foreground || restoring) Box(Modifier.fillMaxSize().background(Mizan.colors.bg))
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appLock.onResume()
    }

    override fun onPause() {
        appLock.onBackground()
        super.onPause()
    }

    override fun onDestroy() {
        appLock.close()
        super.onDestroy()
    }
}
