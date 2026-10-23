// Copyright (c) 2026 Mizan contributors
package app.mizan.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.mizan.data.inflation.InflationRepository
import dagger.hilt.android.EntryPointAccessors

class InflationRefreshWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        inflationRepository().refresh().fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < 3) Result.retry() else Result.failure() },
        )

    private fun inflationRepository(): InflationRepository =
        EntryPointAccessors.fromApplication(applicationContext, WorkerEntryPoint::class.java).inflationRepository()
}
