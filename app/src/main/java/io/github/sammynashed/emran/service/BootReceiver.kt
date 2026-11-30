package io.github.sammynashed.emran.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Re-arms the prayer alarms whenever something could have wiped or shifted them: reboot, app update,
 * the clock being changed, or the time zone changing (travel). Also keeps a daily safety-net job.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // A new day, a changed clock or zone, or an update: the widgets redraw now and re-arm their next change.
        io.github.sammynashed.emran.glance.DirectWidgets.redrawAsync(this, context)
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                reschedule(context)
                io.github.sammynashed.emran.data.update.PatchUpdate.announceIfUpdated(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED -> reschedule(context)
            Intent.ACTION_TIMEZONE_CHANGED -> {
                reschedule(context)
                // A new time zone usually means a trip: let "follow my location" look again on the next open.
                io.github.sammynashed.emran.data.LocationFollower.flagMoved(context)
            }
        }
    }

    companion object {
        fun reschedule(context: Context) {
            try {
                val wm = WorkManager.getInstance(context)
                wm.enqueue(OneTimeWorkRequestBuilder<PrayerScheduleWorker>().build())
                ensureDaily(context)
                // The help-chat + posts background sync (new-post / new-reply
                // notifications) is periodic, so it also needs re-arming here.
                BackgroundSyncWorker.schedule(context)
            } catch (e: Exception) {
                android.util.Log.e("BootReceiver", "WorkManager schedule failed", e)
            }
        }

        /** Once a day, top up the alarms even if no receiver ever fired. */
        fun ensureDaily(context: Context) {
            val req = PeriodicWorkRequestBuilder<PrayerScheduleWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("prayer_daily_topup", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
