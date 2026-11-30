package io.github.sammynashed.emran.data.posts

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unread-posts tracking for the «جديد» badge on the «المنشورات» row in
 * Settings (same gold pill as the assistant row).
 *
 * The newest post id of the last list the user actually opened is saved.
 * A fresh fetch whose newest id differs means there are unread posts: the
 * badge shows. Opening the posts page clears it. The first fetch ever
 * seen sets the baseline without badging — everything is "new" to a fresh
 * install, and a badge that can never have been earned is noise.
 */
object PostsUnread {
    private const val PREFS = "ahmadi_posts_unread"
    private const val KEY_LAST_SEEN_ID = "last_seen_post_id"
    private const val KEY_UNREAD = "has_unread"

    private val _hasUnread = MutableStateFlow(false)
    val hasUnread: StateFlow<Boolean> = _hasUnread.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Reads the saved flag into the flow (call when the app starts / the badge is drawn). */
    fun ensureLoaded(context: Context) {
        _hasUnread.value = prefs(context).getBoolean(KEY_UNREAD, false)
    }

    /**
     * Compares a fresh list against what the user last saw.
     * Returns true when there are posts newer than the last seen one (and
     * sets the badge); false otherwise. The baseline moves here as well as
     * in [markSeen]: otherwise the worker would notify for the same newest
     * post again on every 15-minute run until the page is opened. The
     * badge is the separate KEY_UNREAD flag, so it still stays up until
     * the user actually opens the page.
     */
    fun noteFreshList(context: Context, posts: List<Post>): Boolean {
        val latest = posts.firstOrNull()?.id ?: return false
        val p = prefs(context)
        val lastSeen = p.getString(KEY_LAST_SEEN_ID, null)
        if (lastSeen == null) {
            // First list ever: baseline, no badge.
            p.edit().putString(KEY_LAST_SEEN_ID, latest).apply()
            return false
        }
        if (latest == lastSeen) return false
        p.edit().putBoolean(KEY_UNREAD, true).putString(KEY_LAST_SEEN_ID, latest).apply()
        _hasUnread.value = true
        return true
    }

    /** The posts page was opened: everything up to [latestId] is now read. */
    fun markSeen(context: Context, latestId: String?) {
        val e = prefs(context).edit().putBoolean(KEY_UNREAD, false)
        if (latestId != null) e.putString(KEY_LAST_SEEN_ID, latestId)
        e.apply()
        _hasUnread.value = false
    }
}
