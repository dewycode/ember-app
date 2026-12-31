package com.example.data.commitment

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Conservative, battery-friendly background check run via WorkManager.
 * Respects Android Doze and OEM restrictions — does not guarantee exact execution times.
 */
class PermissionCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val source = inputData.getString(KEY_SOURCE) ?: "periodic_worker"
        return try {
            CommitmentProtectionRepository.getInstance(applicationContext)
                .evaluateAndRecordPermissions(source = source)
            // Check persisted Time Delay requests after restarts/reboots or periodic wakeups.
            runCatching {
                val ready = com.example.data.accountability.AccountabilityRepository
                    .getInstance(applicationContext)
                    .findReadyTimeDelayRequests()
                ready.firstOrNull()?.let { req ->
                    com.example.data.accountability.AccountabilityNotifier.notifyTimeDelayReady(
                        context = applicationContext,
                        requestId = req.id,
                        featureLabel = req.feature.title
                    )
                }
            }
            runCatching {
                com.example.data.journal.WorkManagerJournalReminderScheduler
                    .resyncUpcomingReminders(applicationContext)
            }
            runCatching {
                com.example.data.study.WorkManagerStudyTimerScheduler
                    .resyncActiveTimer(applicationContext)
            }
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_SOURCE = "check_source"
        const val UNIQUE_PERIODIC_WORK_NAME = "ember_commitment_permission_check"
    }
}

object ProtectionWorkScheduler {
    private const val PERIODIC_INTERVAL_MINUTES = 30L
    private const val FLEX_INTERVAL_MINUTES = 10L

    fun schedulePeriodic(context: Context) {
        val input = Data.Builder()
            .putString(PermissionCheckWorker.KEY_SOURCE, "periodic_worker")
            .build()
        val request = PeriodicWorkRequestBuilder<PermissionCheckWorker>(
            PERIODIC_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
            FLEX_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .setInputData(input)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PermissionCheckWorker.UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun enqueueImmediateCheck(context: Context, source: String) {
        val input = Data.Builder()
            .putString(PermissionCheckWorker.KEY_SOURCE, source)
            .build()
        val request = OneTimeWorkRequestBuilder<PermissionCheckWorker>()
            .setInputData(input)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }

    fun cancelAll(context: Context) {
        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(PermissionCheckWorker.UNIQUE_PERIODIC_WORK_NAME)
            wm.cancelAllWork()
        }
    }
}
