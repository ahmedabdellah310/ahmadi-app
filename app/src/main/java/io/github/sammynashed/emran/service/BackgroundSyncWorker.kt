package io.github.sammynashed.emran.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.sammynashed.emran.MainActivity
import io.github.sammynashed.emran.R
import io.github.sammynashed.emran.data.helpchat.HelpChatApi
import io.github.sammynashed.emran.data.helpchat.HelpChatRepository
import io.github.sammynashed.emran.data.posts.PostsUnread
import io.github.sammynashed.emran.data.posts.fetchPosts
import java.util.concurrent.TimeUnit

/**
 * Keeps the help chat and the posts feed alive while the user is away
 * from those screens — no FCM (the app has none), so this is a periodic
 * WorkManager job (15 minutes, the platform minimum) that pulls the
 * same REST endpoints the screens themselves poll, and posts a local
 * notification when something new arrived.
 *
 * - New posts: [fetchPosts] compared against the last list the user
 *   opened ([PostsUnread]); a new newest post also raises the «جديد»
 *   badge in Settings.
 * - New assistant replies: the help-chat sync ([HelpChatRepository]) is
 *   run, then the newest bot row is compared with the last one already
 *   notified about. A reply that arrived while the chat screen was open
 *   never notifies: the screen heartbeats [HelpChatSeen.markOpen] every
 *   few seconds while it is composed, and the worker skips anything
 *   newer than that heartbeat.
 *
 * Notifications need POST_NOTIFICATIONS: the app already asks for it on
 * launch (MainActivity.adhanSetupChain) and in onboarding, so this
 * worker only posts when it is already granted — it never prompts.
 * Tapping a notification opens the app straight on the posts page or
 * the help chat (the MainActivity ROUTE extra).
 */
object HelpChatSeen {
    private const val PREFS = "ahmadi_helpchat_seen"
    private const val KEY_LAST_OPEN_MS = "last_open_ms"
    private const val KEY_LAST_NOTIFIED_BOT_AT = "last_notified_bot_at"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Called every few seconds while the help-chat screen is composed. */
    fun markOpen(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_OPEN_MS, System.currentTimeMillis()).apply()
    }

    fun lastOpenMs(context: Context): Long = prefs(context).getLong(KEY_LAST_OPEN_MS, 0L)

    fun lastNotifiedBotAt(context: Context): Long = prefs(context).getLong(KEY_LAST_NOTIFIED_BOT_AT, 0L)

    fun setLastNotifiedBotAt(context: Context, atMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_NOTIFIED_BOT_AT, atMs).apply()
    }
}

class BackgroundSyncWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching { syncPosts() }
        runCatching { syncHelpChat() }
        return Result.success()
    }

    private fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            applicationContext, android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun notify(route: String, requestCode: Int, title: String, text: String) {
        if (!notificationsAllowed()) return
        val context = applicationContext
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "تحديثات الأحمدي", NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "منشورات جديدة وردود مساعد الأحمدي" }
            )
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("ROUTE", route)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_emran)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { manager.notify(requestCode, notification) }
    }

    /** New posts since the user last opened the page → badge + notification. */
    private suspend fun syncPosts() {
        val fresh = fetchPosts(applicationContext)
        if (PostsUnread.noteFreshList(applicationContext, fresh)) {
            val lang = applicationContext.getSharedPreferences("emran_settings", Context.MODE_PRIVATE)
                .getString("current_language", "en") ?: "en"
            notify(
                route = "posts", requestCode = NOTIF_POSTS_ID,
                title = if (lang == "ar") "منشور جديد من الأحمدي" else "New post from Alahmady",
                text = if (lang == "ar") "اضغط لعرض المنشورات" else "Tap to see the posts",
            )
        }
    }

    /** New bot reply since the chat was last open → notification (never while it is open). */
    private suspend fun syncHelpChat() {
        val context = applicationContext
        val repo = HelpChatRepository(context)
        runCatching { repo.syncFromServer() }
        runCatching { repo.sendPending() }
        val sessionId = runCatching { repo.ensureSessionId() }.getOrNull() ?: return
        val remote = runCatching { HelpChatApi.fetchMessages(sessionId) }.getOrNull() ?: return
        val newestBot = remote.filter { it.direction == "bot" }.maxByOrNull { it.createdAtMillis } ?: return
        val lastNotified = HelpChatSeen.lastNotifiedBotAt(context)
        if (lastNotified == 0L) {
            // First run: baseline, never notify for a reply that predates this job.
            HelpChatSeen.setLastNotifiedBotAt(context, newestBot.createdAtMillis)
            return
        }
        if (newestBot.createdAtMillis <= lastNotified) return
        // The chat screen heartbeats while it is open; a reply newer than
        // the heartbeat (plus a grace window) arrived while the user was away.
        // The heartbeat must ALSO be fresh (within OPEN_RECENCY_MS of now):
        // a stale heartbeat only means the screen *was* open once, and
        // suppressing on it would swallow a reply the user never saw
        // (the heartbeat used to keep firing from the background — see
        // HelpChatScreen — so a reply that arrived hours after the user
        // left still looked "seen", and was then marked notified below,
        // losing the notification permanently).
        val lastOpen = HelpChatSeen.lastOpenMs(context)
        val chatOpenNow = lastOpen > 0L &&
            System.currentTimeMillis() - lastOpen <= OPEN_RECENCY_MS
        if (chatOpenNow && newestBot.createdAtMillis <= lastOpen + OPEN_GRACE_MS) {
            HelpChatSeen.setLastNotifiedBotAt(context, newestBot.createdAtMillis)
            return
        }
        val lang = context.getSharedPreferences("emran_settings", Context.MODE_PRIVATE)
            .getString("current_language", "en") ?: "en"
        notify(
            route = "help_chat", requestCode = NOTIF_REPLY_ID,
            title = if (lang == "ar") "رد جديد من مساعد الأحمدي" else "New reply from Alahmady Assistant",
            text = if (lang == "ar") "اضغط لعرض الرد" else "Tap to see the reply",
        )
        HelpChatSeen.setLastNotifiedBotAt(context, newestBot.createdAtMillis)
    }

    companion object {
        const val CHANNEL_ID = "ahmadi_updates"
        const val NOTIF_POSTS_ID = 9201
        const val NOTIF_REPLY_ID = 9202
        private const val OPEN_GRACE_MS = 10_000L
        /** A heartbeat older than this means the chat is not open now. */
        private const val OPEN_RECENCY_MS = 30_000L
        private const val UNIQUE_NAME = "ahmadi_background_sync"

        /** Every 15 minutes (the platform minimum), only when online. Keeps any existing schedule. */
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<BackgroundSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
            }
        }
    }
}
