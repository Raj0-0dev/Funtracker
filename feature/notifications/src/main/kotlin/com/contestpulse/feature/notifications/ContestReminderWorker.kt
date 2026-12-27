package com.contestpulse.feature.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.contestpulse.core.data.DataModuleContainer
import java.util.concurrent.TimeUnit

class ContestReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = DataModuleContainer.repository(applicationContext)
        val prefsRepo = DataModuleContainer.preferencesRepository(applicationContext)

        val snapshot = repo.getAllEnabledUpcomingContestsOnce()
        val prefs = snapshot.preferences
        val hasAnySubscription = prefs.subscribedPlatforms.isNotEmpty() || prefs.subscribedContestIds.isNotEmpty()
        if (
            !prefs.notificationsEnabled ||
            !hasAnySubscription ||
            !ContestNotificationHelper.hasNotificationPermission(applicationContext)
        ) {
            return Result.success()
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val notifiedIds = prefsRepo.getNotifiedContestIdsOnce()
        val plan = ReminderEvaluator.evaluate(
            contests = snapshot.contests,
            subscribedPlatforms = prefs.subscribedPlatforms,
            subscribedIds = prefs.subscribedContestIds,
            mutedIds = prefs.mutedContestIds,
            notifiedIds = notifiedIds,
            leadMinutes = prefs.clampedReminderMinutes,
            nowEpochSec = nowSec,
        )

        if (plan.contestsToNotifyNow.isNotEmpty()) {
            plan.contestsToNotifyNow.forEach { contest ->
                ContestNotificationHelper.showContestReminder(applicationContext, contest, nowSec)
            }
            prefsRepo.markContestsNotified(plan.contestsToNotifyNow.map { it.id }.toSet())
        }

        plan.nextCheckDelaySeconds?.let { delaySec ->
            ContestReminderScheduler.scheduleDelayedCheck(applicationContext, delaySec)
        }

        return Result.success()
    }
}

object ContestReminderScheduler {

    private const val REMINDER_WORK_NAME = "contest_pulse_next_reminder"

    suspend fun reschedule(context: Context) {
        val appContext = context.applicationContext
        val workManager = WorkManager.getInstance(appContext)
        val repo = DataModuleContainer.repository(appContext)
        val prefsRepo = DataModuleContainer.preferencesRepository(appContext)

        val snapshot = repo.getAllEnabledUpcomingContestsOnce()
        val prefs = snapshot.preferences
        val hasAnySubscription = prefs.subscribedPlatforms.isNotEmpty() || prefs.subscribedContestIds.isNotEmpty()
        if (
            !prefs.notificationsEnabled ||
            !hasAnySubscription ||
            !ContestNotificationHelper.hasNotificationPermission(appContext)
        ) {
            workManager.cancelUniqueWork(REMINDER_WORK_NAME)
            return
        }

        ContestNotificationHelper.ensureChannel(appContext)

        val nowSec = System.currentTimeMillis() / 1000L
        val notifiedIds = prefsRepo.getNotifiedContestIdsOnce()
        val plan = ReminderEvaluator.evaluate(
            contests = snapshot.contests,
            subscribedPlatforms = prefs.subscribedPlatforms,
            subscribedIds = prefs.subscribedContestIds,
            mutedIds = prefs.mutedContestIds,
            notifiedIds = notifiedIds,
            leadMinutes = prefs.clampedReminderMinutes,
            nowEpochSec = nowSec,
        )

        if (plan.contestsToNotifyNow.isNotEmpty()) {
            scheduleDelayedCheck(appContext, delaySeconds = 0L)
        } else if (plan.nextCheckDelaySeconds != null) {
            scheduleDelayedCheck(appContext, delaySeconds = plan.nextCheckDelaySeconds)
        } else {
            workManager.cancelUniqueWork(REMINDER_WORK_NAME)
        }
    }

    internal fun scheduleDelayedCheck(context: Context, delaySeconds: Long) {
        val request = OneTimeWorkRequestBuilder<ContestReminderWorker>()
            .setInitialDelay(delaySeconds.coerceAtLeast(0L), TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            REMINDER_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
