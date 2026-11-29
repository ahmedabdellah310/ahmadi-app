package io.github.sammynashed.emran.data.helpchat

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * «مساعد الأحمدي AI» — the in-app help chat.
 *
 * Transport is Supabase (project nusus) exactly like Maknouni's chat: tables +
 * REST, no Realtime/WebSocket client in the app — the screen polls every 2 s
 * while it is open. The bot's replies are written by Ahmed's Telegram bot
 * pipeline (a bridge on the server side); this code only reads and writes
 * Supabase and never invents replies locally.
 *
 * Reactions are stored as {"❤️": ["<session_key>", ...]} — one entry per
 * session that reacted with that emoji, so a tap toggles the caller's own key.
 * A voice message keeps its length in seconds in [HelpChatRemote.content]
 * (plain digits, e.g. "12"); there is no duration column on the server.
 */
object HelpChatJson {

    /** One message row from help_chat_messages. */
    data class Remote(
        val id: String,
        val sessionId: String,
        val direction: String, // 'user' | 'bot'
        val kind: String, // 'text' | 'image' | 'voice'
        val content: String,
        val mediaUrl: String?,
        val replyToId: String?,
        val reactions: Map<String, List<String>>,
        val deletedFor: List<String>,
        val deletedForEveryone: Boolean,
        val status: String, // 'pending' | 'processing' | 'answered'
        val createdAtMillis: Long,
    )

    fun parseMessage(obj: JSONObject): Remote {
        val reactions = mutableMapOf<String, List<String>>()
        val r = obj.optJSONObject("reactions")
        if (r != null) {
            val keys = r.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = r.optJSONArray(k)
                val list = mutableListOf<String>()
                if (arr != null) {
                    for (i in 0 until arr.length()) list.add(arr.optString(i))
                }
                reactions[k] = list
            }
        }
        val deletedFor = mutableListOf<String>()
        val d = obj.optJSONArray("deleted_for")
        if (d != null) {
            for (i in 0 until d.length()) deletedFor.add(d.optString(i))
        }
        return Remote(
            id = obj.optString("id"),
            sessionId = obj.optString("session_id"),
            direction = obj.optString("direction", "user"),
            kind = obj.optString("kind", "text"),
            content = obj.optString("content", ""),
            mediaUrl = obj.optString("media_url").takeIf { it.isNotBlank() },
            replyToId = obj.optString("reply_to_id").takeIf { it.isNotBlank() },
            reactions = reactions,
            deletedFor = deletedFor,
            deletedForEveryone = obj.optBoolean("deleted_for_everyone", false),
            status = obj.optString("status", "pending"),
            createdAtMillis = parseIsoMillis(obj.optString("created_at")),
        )
    }

    fun parseMessages(arrayJson: String): List<Remote> {
        val out = mutableListOf<Remote>()
        val arr = JSONArray(arrayJson)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("id").isBlank()) continue
            out.add(parseMessage(obj))
        }
        return out
    }

    fun reactionsToJson(reactions: Map<String, List<String>>): String {
        val obj = JSONObject()
        for ((emoji, keys) in reactions) {
            obj.put(emoji, JSONArray(keys))
        }
        return obj.toString()
    }

    fun jsonToReactions(json: String): Map<String, List<String>> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val out = mutableMapOf<String, List<String>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.optJSONArray(k)
                val list = mutableListOf<String>()
                if (arr != null) {
                    for (i in 0 until arr.length()) list.add(arr.optString(i))
                }
                out[k] = list
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun deletedForToJson(keys: List<String>): String = JSONArray(keys).toString()

    fun jsonToDeletedFor(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { arr.optString(it) }
        }.getOrDefault(emptyList())
    }

    /** Supabase returns ISO-8601 with microseconds and a +00:00 offset. */
    fun parseIsoMillis(iso: String): Long {
        if (iso.isBlank()) return System.currentTimeMillis()
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
    }
}
