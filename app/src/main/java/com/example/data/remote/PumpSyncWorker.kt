package com.example.data.remote

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.FuelDeskApplication

class PumpSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? FuelDeskApplication ?: return Result.success()
    val pumpId = inputData.getString(KEY_PUMP_ID)
    val ok = app.pumpSyncCoordinator.syncOnceFromWorker(pumpId)
    return if (ok) Result.success() else Result.retry()
  }

  companion object {
    const val KEY_PUMP_ID = "pumpId"
  }
}
