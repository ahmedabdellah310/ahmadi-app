package io.github.sammynashed.emran.data.helpchat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import io.github.sammynashed.emran.data.helpchat.HelpChatJson
import io.github.sammynashed.emran.data.local.db.AppDatabase
import io.github.sammynashed.emran.data.local.db.HelpChatDao
import io.github.sammynashed.emran.data.local.model.HelpChatMessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * «مساعد الأحمدي AI» — local store + sync.
 *
 * One anonymous session per install: a random session_key is generated once
 * and kept in SharedPreferences; the server row is created on the first
 * message. Room is the screen's source of truth (cache-first: the list shows
 * instantly from the device, then the 2 s poll revalidates it against
 * Supabase). The outbox is every row whose remoteId is still null: it is
 * saved locally first, shown at once with a clock, and sent (with its media
 * uploaded first) whenever the network allows — the loop retries every cycle,
 * so a message written on a dead connection goes out on its own when the
 * connection returns, even if the app was closed and reopened.
 */
class HelpChatRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("emran_settings", Context.MODE_PRIVATE)
    private val dao: HelpChatDao = AppDatabase.getDatabase(appContext).helpChatDao()

    /** Stable anonymous identity for this install; never tied to a login or a phone number. */
    val sessionKey: String =
        prefs.getString(PREF_SESSION_KEY, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(PREF_SESSION_KEY, it).apply()
        }

    val messages: Flow<List<HelpChatMessageEntity>> = dao.all()

    /**
     * Consecutive failed send attempts per local row (in memory only). After
     * MAX_SEND_ATTEMPTS the row is marked 'failed' and shown as such instead
     * of hanging on the clock forever — a voice note whose upload the server
     * rejects (e.g. Catbox) fails every time, so it must surface, not spin.
     */
    private val sendFailures = mutableMapOf<String, Int>()

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** The remote session row id, creating the row on first use. Null when offline. */
    suspend fun ensureSessionId(): String? {
        prefs.getString(PREF_SESSION_ID, null)?.let { return it }
        return try {
            val id = HelpChatApi.findSessionId(sessionKey) ?: HelpChatApi.createSession(sessionKey)
            if (id != null) prefs.edit().putString(PREF_SESSION_ID, id).apply()
            id
        } catch (_: Exception) {
            null
        }
    }

    /** Pulls the server's rows for this session into Room. The server is
     * authoritative for remote fields; local-only flags and the pending media
     * path are kept. Throws on transport errors; the caller retries.
     *
     * Dedupe: when a server row arrives, a local echo of the same message
     * (same direction + kind + content, created minutes earlier, still
     * unsent) is MERGED into the server row — the echo takes the server id
     * instead of a second bubble appearing next to it. Any other local row
     * already carrying that server id is deleted. */
    suspend fun syncFromServer() {
        val sessionId = ensureSessionId() ?: return
        val remote = HelpChatApi.fetchMessages(sessionId)
        for (row in remote) {
            val existing = dao.byRemoteId(row.id)
            if (existing != null) {
                dao.upsert(
                    existing.copy(
                        content = row.content,
                        mediaUrl = row.mediaUrl,
                        replyToId = row.replyToId,
                        reactionsJson = HelpChatJson.reactionsToJson(row.reactions),
                        deletedForJson = HelpChatJson.deletedForToJson(row.deletedFor),
                        deletedForEveryone = row.deletedForEveryone,
                        hiddenLocally = existing.hiddenLocally || sessionKey in row.deletedFor,
                        status = row.status,
                        createdAt = row.createdAtMillis,
                    )
                )
                dao.deleteDuplicates(row.id, existing.localId)
            } else {
                val echo = findEchoFor(row)
                if (echo != null) {
                    // The echo IS this server row: adopt the server id and
                    // keep the local media path until the upload lands.
                    dao.upsert(
                        echo.copy(
                            remoteId = row.id,
                            content = row.content,
                            mediaUrl = row.mediaUrl ?: echo.mediaUrl,
                            replyToId = row.replyToId,
                            reactionsJson = HelpChatJson.reactionsToJson(row.reactions),
                            deletedForJson = HelpChatJson.deletedForToJson(row.deletedFor),
                            deletedForEveryone = row.deletedForEveryone,
                            hiddenLocally = echo.hiddenLocally || sessionKey in row.deletedFor,
                            status = row.status,
                            createdAt = row.createdAtMillis,
                        )
                    )
                    dao.deleteDuplicates(row.id, echo.localId)
                } else {
                    dao.upsert(
                        HelpChatMessageEntity(
                            localId = row.id,
                            remoteId = row.id,
                            sessionKey = sessionKey,
                            direction = row.direction,
                            kind = row.kind,
                            content = row.content,
                            mediaUrl = row.mediaUrl,
                            localMediaPath = null,
                            replyToId = row.replyToId,
                            reactionsJson = HelpChatJson.reactionsToJson(row.reactions),
                            deletedForJson = HelpChatJson.deletedForToJson(row.deletedFor),
                            deletedForEveryone = row.deletedForEveryone,
                            hiddenLocally = sessionKey in row.deletedFor,
                            pinnedLocally = false,
                            voiceDurationSec = row.content.toIntOrNull() ?: 0,
                            status = row.status,
                            createdAt = row.createdAtMillis,
                        )
                    )
                }
            }
        }
    }

    /** The unsent local echo of a server row, if exactly one fits. */
    private suspend fun findEchoFor(row: HelpChatJson.Remote): HelpChatMessageEntity? {
        val candidates = dao.findEchoCandidates(
            direction = row.direction,
            kind = row.kind,
            content = row.content,
            sinceMillis = row.createdAtMillis - ECHO_MATCH_WINDOW_MS,
        )
        return candidates.firstOrNull()
    }

    /** Sends every outbox row: media first (when it still has a local file),
     * then the message itself. One failure only skips that row until the next
     * cycle; it never blocks the others.
     *
     * Idempotency: the whole outbox is sent under one Mutex. The screen's
     * 2 s loop and the immediate send after a tap both call this — without
     * the lock two runs read the same unsent row and inserted it TWICE on
     * the server (the live session showed the same photo and the same text
     * twice, and the bot answered twice). With the lock, the second run
     * re-reads the outbox after the first finishes and finds it empty.
     * A media upload that keeps failing never blocks the other rows, and
     * after MAX_SEND_ATTEMPTS the row is marked 'failed' and shown as such
     * instead of hanging on the clock forever. */
    suspend fun sendPending() {
        sendMutex.withLock { sendPendingLocked() }
    }

    private suspend fun sendPendingLocked() {
        val sessionId = ensureSessionId() ?: return
        for (msg in dao.unsent()) {
            try {
                var mediaUrl = msg.mediaUrl
                if (mediaUrl == null && msg.localMediaPath != null) {
                    val file = File(msg.localMediaPath)
                    if (!file.exists()) {
                        // The local file is gone (cache cleared): this media
                        // message can never be sent; mark it failed instead
                        // of retrying a file that will never exist again.
                        markFailed(msg)
                        continue
                    }
                    mediaUrl = HelpChatApi.uploadMedia(file, file.name)
                    if (mediaUrl == null) {
                        noteSendFailure(msg)
                        continue
                    }
                    dao.upsert(msg.copy(mediaUrl = mediaUrl))
                }
                val posted = HelpChatApi.insertMessage(
                    sessionId = sessionId,
                    direction = msg.direction,
                    kind = msg.kind,
                    content = msg.content,
                    mediaUrl = mediaUrl,
                    replyToId = msg.replyToId?.let { resolveRemoteReplyId(it) },
                )
                if (posted == null) {
                    noteSendFailure(msg)
                    continue
                }
                sendFailures.remove(msg.localId)
                dao.upsert(
                    msg.copy(
                        remoteId = posted.id,
                        mediaUrl = mediaUrl,
                        status = posted.status,
                        createdAt = posted.createdAtMillis,
                    )
                )
            } catch (_: Exception) {
                noteSendFailure(msg)
            }
        }
    }

    /** One failed attempt; after MAX_SEND_ATTEMPTS the row shows as failed. */
    private suspend fun noteSendFailure(msg: HelpChatMessageEntity) {
        val fails = (sendFailures[msg.localId] ?: 0) + 1
        if (fails >= MAX_SEND_ATTEMPTS) {
            sendFailures.remove(msg.localId)
            markFailed(msg)
        } else {
            sendFailures[msg.localId] = fails
        }
    }

    private suspend fun markFailed(msg: HelpChatMessageEntity) {
        dao.upsert(msg.copy(status = "failed"))
    }

    /** Retries a failed row in place: same local id, never a second row. */
    suspend fun retryMessage(localId: String) {
        val msg = dao.byLocalId(localId) ?: return
        if (msg.remoteId != null) return
        sendFailures.remove(localId)
        dao.upsert(msg.copy(status = "pending"))
    }

    /** A reply_to_id may point at a local row that has not been uploaded yet;
     * the server only accepts remote ids, so an un-uploaded target is dropped
     * from the quote (the local quote still renders from the local row). */
    private suspend fun resolveRemoteReplyId(replyToId: String): String? {
        dao.byLocalId(replyToId)?.remoteId?.let { return it }
        dao.byRemoteId(replyToId)?.let { return it.remoteId }
        return null
    }

    suspend fun sendText(text: String, replyToLocalId: String?) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        dao.upsert(
            HelpChatMessageEntity(
                localId = UUID.randomUUID().toString(),
                remoteId = null,
                sessionKey = sessionKey,
                direction = "user",
                kind = "text",
                content = trimmed,
                mediaUrl = null,
                localMediaPath = null,
                replyToId = replyToLocalId,
                reactionsJson = "{}",
                deletedForJson = "[]",
                deletedForEveryone = false,
                hiddenLocally = false,
                pinnedLocally = false,
                voiceDurationSec = 0,
                status = "pending",
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    /** Compresses the picked picture (max 1280 px, JPEG ~72) and queues it. */
    suspend fun sendImage(imageUri: Uri) {
        val file = compressImage(imageUri) ?: return
        dao.upsert(
            HelpChatMessageEntity(
                localId = UUID.randomUUID().toString(),
                remoteId = null,
                sessionKey = sessionKey,
                direction = "user",
                kind = "image",
                content = "",
                mediaUrl = null,
                localMediaPath = file.absolutePath,
                replyToId = null,
                reactionsJson = "{}",
                deletedForJson = "[]",
                deletedForEveryone = false,
                hiddenLocally = false,
                pinnedLocally = false,
                voiceDurationSec = 0,
                status = "pending",
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    /** Queues a recorded voice file; [durationSec] is kept in `content` so it
     * round-trips through the server (there is no duration column). */
    suspend fun sendVoice(audioFile: File, durationSec: Int) {
        dao.upsert(
            HelpChatMessageEntity(
                localId = UUID.randomUUID().toString(),
                remoteId = null,
                sessionKey = sessionKey,
                direction = "user",
                kind = "voice",
                content = durationSec.coerceAtLeast(0).toString(),
                mediaUrl = null,
                localMediaPath = audioFile.absolutePath,
                replyToId = null,
                reactionsJson = "{}",
                deletedForJson = "[]",
                deletedForEveryone = false,
                hiddenLocally = false,
                pinnedLocally = false,
                voiceDurationSec = durationSec.coerceAtLeast(0),
                status = "pending",
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    /** Toggles my own reaction on a message (optimistic locally, then the server). */
    suspend fun toggleReaction(localId: String, emoji: String) {
        val msg = dao.byLocalId(localId) ?: return
        val map = HelpChatJson.jsonToReactions(msg.reactionsJson).toMutableMap()
        val list = map[emoji]?.toMutableList() ?: mutableListOf()
        if (sessionKey in list) list.remove(sessionKey) else list.add(sessionKey)
        if (list.isEmpty()) map.remove(emoji) else map[emoji] = list
        val json = HelpChatJson.reactionsToJson(map)
        dao.upsert(msg.copy(reactionsJson = json))
        msg.remoteId?.let { remoteId ->
            runCatching {
                HelpChatApi.patchMessage(
                    remoteId,
                    JSONObject().put("reactions", JSONObject(json)),
                )
            }
        }
    }

    /** Delete for me: the row is hidden on this device and my key joins its
     * deleted_for array on the server, so it stays hidden everywhere I am. */
    suspend fun deleteForMe(localId: String) {
        val msg = dao.byLocalId(localId) ?: return
        val list = HelpChatJson.jsonToDeletedFor(msg.deletedForJson).toMutableList()
        if (sessionKey !in list) list.add(sessionKey)
        dao.upsert(
            msg.copy(
                deletedForJson = HelpChatJson.deletedForToJson(list),
                hiddenLocally = true,
            )
        )
        msg.remoteId?.let { remoteId ->
            runCatching {
                HelpChatApi.patchMessage(
                    remoteId,
                    JSONObject().put("deleted_for", JSONArray(list)),
                )
            }
        }
    }

    /** Delete for everyone: the server flags the row; every device renders it
     * as «تم حذف هذه الرسالة» on the next poll. */
    suspend fun deleteForEveryone(localId: String) {
        val msg = dao.byLocalId(localId) ?: return
        dao.upsert(msg.copy(deletedForEveryone = true))
        msg.remoteId?.let { remoteId ->
            runCatching {
                HelpChatApi.patchMessage(
                    remoteId,
                    JSONObject().put("deleted_for_everyone", true),
                )
            }
        }
    }

    /** A pin lives on this device only — the server has no pin column. */
    suspend fun togglePin(localId: String) {
        val msg = dao.byLocalId(localId) ?: return
        dao.upsert(msg.copy(pinnedLocally = !msg.pinnedLocally))
    }

    /** Decodes the picked picture scaled to at most 1280 px on a side and
     * writes it as JPEG quality 72 into the cache dir, so it uploads even on
     * a weak connection. Null when the picture cannot be read. */
    private fun compressImage(uri: Uri): File? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (w / sample > MAX_IMAGE_SIDE || h / sample > MAX_IMAGE_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            val out = File(appContext.cacheDir, "helpchat-img-${System.currentTimeMillis()}.jpg")
            FileOutputStream(out).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            }
            if (!bitmap.isRecycled) bitmap.recycle()
            out
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREF_SESSION_KEY = "help_chat_session_key"
        private const val PREF_SESSION_ID = "help_chat_session_id"
        private const val MAX_IMAGE_SIDE = 1280
        private const val JPEG_QUALITY = 72
        /** Failed send attempts before a row is shown as failed, not pending. */
        private const val MAX_SEND_ATTEMPTS = 3
        /** A server row can only be the echo of a local row this recent. */
        private const val ECHO_MATCH_WINDOW_MS = 10 * 60 * 1000L
    }

    /** Serialises the outbox: two concurrent send runs used to insert the
     * same message twice on the server (see sendPending). */
    private val sendMutex = Mutex()
}
