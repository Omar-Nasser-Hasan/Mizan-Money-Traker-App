// Copyright (c) 2026 Mizan contributors
package app.mizan

import android.app.Application
import androidx.glance.appwidget.updateAll
import androidx.room.InvalidationTracker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.mizan.data.db.AppDatabase
import app.mizan.data.inflation.InflationRepository
import app.mizan.data.repository.MizanRepository
import app.mizan.notify.NotificationChannels
import app.mizan.quick.QuickEntryWidget
import app.mizan.worker.DailyReminderScheduler
import app.mizan.worker.FxRefreshWorker
import app.mizan.worker.InflationRefreshWorker
import app.mizan.worker.TrashPurgeWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class MizanApplication : Application() {
    @Inject lateinit var repository: MizanRepository

    @Inject lateinit var inflationRepository: InflationRepository

    @Inject lateinit var database: AppDatabase

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Persist on the crashing thread. A background writer can be killed together with
            // the process before its write reaches disk, leaving About with an empty log.
            runCatching {
                app.mizan.data.backup.LocalCrashLog
                    .write(java.io.File(filesDir, "logs"), error)
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
        NotificationChannels.create(this)
        // Any change to the ledger (a record, an edit, a delete, an import) refreshes the widget's "today" figure.
        database.invalidationTracker.addObserver(
            object : InvalidationTracker.Observer("transactions", "entries") {
                override fun onInvalidated(tables: Set<String>) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runCatching { QuickEntryWidget().updateAll(this@MizanApplication) }
                    }
                }
            },
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            repository.zakatAnniversary()?.let { (month, day) ->
                app.mizan.worker.ZakatReminderSchedule
                    .schedule(this@MizanApplication, month, day)
            }
            repository.seedReferenceData()
            repository.completePartialIncomeEffects()
            repository.blankHandledInboxText()
            repository.purgeExports()
            // The first start on restored data succeeded (the database opened and seeded), so the safety copies can go.
            app.mizan.data.backup.BackupArchive
                .deletePreRestoreCopies(this@MizanApplication)
            repository.refreshFxIfMissingOrStale()
            repository.refreshGoldPricesIfStale()
            inflationRepository.refreshIfStale()
            if (repository.dailyExpenseReminderEnabled()) {
                DailyReminderScheduler.schedule(this@MizanApplication, repository.dailyExpenseReminderTime())
            }
        }
        val request =
            PeriodicWorkRequestBuilder<FxRefreshWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "daily-fx-refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "capmas-inflation-refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<InflationRefreshWorker>(30, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "trash-purge",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TrashPurgeWorker>(24, TimeUnit.HOURS).build(),
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            repository.settings.snapshots.map(app.mizan.worker.SettingsWorkPlan::from).distinctUntilChanged().collect {
                app.mizan.worker.SettingsEffects
                    .apply(this@MizanApplication, it)
            }
        }
    }
}
