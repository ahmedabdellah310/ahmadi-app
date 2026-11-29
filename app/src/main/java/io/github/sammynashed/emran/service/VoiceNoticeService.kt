package io.github.sammynashed.emran.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Foreground host for the spoken pre-adhan notice ("اقتربت صلاة X").
 *
 * The notice fires from an exact alarm while the phone is idle/dozing, and the TTS engine is
 * bound asynchronously over IPC — work that must not live in the alarm's [PrayerAlarmReceiver],
 * which only has a `goAsync()` + main-thread Handler behind it and no wake lock (see
 * [VoiceNoticePlayer] for the full diagnosis). This service gives the utterance foreground
 * priority, and the player holds a partial wake lock for its duration, so the system cannot
 * freeze or kill the app mid-sentence. Same pattern as the adhan's [AdhanKeepAliveService].
 *
 * The foreground notice is a silent low-importance notification that disappears the moment
 * the sound ends. Started from [PrayerAlarmReceiver] (alarm path) and from Settings (test).
 */
class VoiceNoticeService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prayer = intent?.getStringExtra(EXTRA_PRAYER) ?: "Isha"
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL, "التنبيه الصوتي قبل الصلاة",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply { description = "Spoken pre-adhan notice"; setSound(null, null) },
                )
            }
            val n = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(io.github.sammynashed.emran.R.drawable.ic_stat_emran)
                .setContentTitle("الأَحْمَدِيّ")
                .setSilent(true)
                .setOngoing(true)
                .build()
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        }.onFailure { android.util.Log.w(TAG, "could not go foreground; the notice plays without it", it) }
        VoiceNoticePlayer.play(this, prayer) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VoiceNoticeService"
        private const val CHANNEL = "emran_voice_notice_v1"
        private const val NOTIFICATION_ID = 7412
        const val EXTRA_PRAYER = "PRAYER_NAME"

        /**
         * Starts the service for [prayerName] (English key or Arabic name). Returns false when
         * Android refuses the foreground start from the background, so the caller can fall back
         * to playing in-process via [VoiceNoticePlayer.play] instead of going silent.
         */
        fun start(context: Context, prayerName: String): Boolean {
            return runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, VoiceNoticeService::class.java).putExtra(EXTRA_PRAYER, prayerName),
                )
                true
            }.onFailure {
                android.util.Log.w(TAG, "foreground start refused; caller falls back to in-process play", it)
            }.getOrDefault(false)
        }
    }
}
