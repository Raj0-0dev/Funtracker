package com.contestpulse.feature.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.SafeUrlValidator
import java.time.ZoneId

object ContestNotificationHelper {

    private const val CHANNEL_ID = "contest_reminders"
    private const val CHANNEL_NAME = "Contest Reminders"
    private const val CHANNEL_DESCRIPTION = "Local alerts before your selected coding contests start"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = CHANNEL_DESCRIPTION
        }
        manager.createNotificationChannel(channel)
    }

    fun showContestReminder(context: Context, contest: Contest, nowEpochSec: Long) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val tapIntent = if (SafeUrlValidator.isAllowedContestUrl(contest.url, contest.platform)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(contest.url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        } else {
            context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            contest.id.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val startLabel = contest.formattedLocalStart(ZoneId.systemDefault(), nowEpochSec)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_contest_notification)
            .setContentTitle("${contest.platform.displayName} starting soon")
            .setContentText("${contest.title} • $startLabel (${contest.formattedDuration()})")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(contest.id.hashCode(), notification)
    }
}
