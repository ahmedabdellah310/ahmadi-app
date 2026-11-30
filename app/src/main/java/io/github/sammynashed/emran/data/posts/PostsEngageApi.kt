package io.github.sammynashed.emran.data.posts

import android.content.Context
import io.github.sammynashed.emran.data.posts.PostsConfig.ENGAGE_API_URL
import io.github.sammynashed.emran.data.update.ForcedUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Posts engagement: likes, comments and the live latest-version link for
 * sharing. Plain HttpURLConnection + org.json throughout — the same
 * no-new-dependency approach as [fetchPosts] and the help chat
 * (HelpChatApi), whose Supabase REST pattern this file copies exactly:
 * "$SUPABASE_URL/rest/v1/<table>" with the `apikey` and
 * `Authorization: Bearer <anon key>` headers, `Prefer:
 * return=representation` on inserts.
 *
 * Likes and comments are anonymous: the device is identified by a UUID
 * generated once and kept in SharedPreferences (see [getDeviceId]), never
 * by any account. RLS on the tables is public read + insert, NO delete by
 * anon — so unliking cannot go through Supabase and instead POSTs to the
 * posts site's /api/engage route, which deletes with the server-side
 * service key.
 *
 * Every function is suspend and runs on Dispatchers.IO; every function
 * throws on transport or HTTP errors (except [likePost], which treats a
 * 409 — the unique post_id+device_id constraint — as "already liked")
 * so the caller can revert an optimistic UI change.
 */
object PostsEngageApi {

    const val SUPABASE_URL = "https://xmkqrzuuaylrucvznyew.supabase.co"

    // Publishable anon key for the nusus project (client-safe by design, same as
    // any Supabase-backed app). Baked in as a constant, exactly like the
    // help chat's HelpChatApi and the updates-site BASE_URL the app already
    // carries. Never a service key: the app must never be able to delete.
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhta3FyenV1YXlscnVjdnpueWV3Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU0Njk3NzgsImV4cCI6MjExMTA0NTc3OH0.1YqjU9d1OpSLudW6Rla4tAH0w8XSZd163C9PQjFdp4o"

    private const val PREFS = "ahmadi_posts_engage"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_AUTHOR_NAME = "author_name"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * The stable anonymous id for this install: a UUID generated once and
     * stored in SharedPreferences ([KEY_DEVICE_ID]), reused on every like
     * and comment so one device can like a post only once.
     */
    fun getDeviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val fresh = UUID.randomUUID().toString()
        p.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    /** The author's remembered display name for comments, or "" when never set. */
    fun getAuthorName(context: Context): String =
        prefs(context).getString(KEY_AUTHOR_NAME, "") ?: ""

    /** Remembers the author's display name for the next comment. */
    fun saveAuthorName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_AUTHOR_NAME, name).apply()
    }

    private fun restUrl(path: String): String = "$SUPABASE_URL/rest/v1/$path"

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
        }

    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun checkOk(conn: HttpURLConnection, body: String) {
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("HTTP ${conn.responseCode}: ${body.take(200)}")
        }
    }

    private fun supabaseGet(path: String): String {
        val conn = open(restUrl(path)).apply {
            requestMethod = "GET"
            setRequestProperty("apikey", SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
            setRequestProperty("Accept", "application/json")
        }
        val body = readBody(conn)
        checkOk(conn, body)
        return body
    }

    private fun supabasePost(path: String, json: JSONObject): String {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val conn = open(restUrl(path)).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("apikey", SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Prefer", "return=representation")
        }
        conn.outputStream.use { it.write(bytes) }
        val body = readBody(conn)
        checkOk(conn, body)
        return body
    }

    /**
     * The value for a post_id column: a JSON number when the id is numeric
     * (the posts site's ids are "1", "2", …), the raw string otherwise —
     * so the same call works whether alahmady_posts.id is an integer or text.
     */
    private fun postIdJson(id: String): Any = id.toLongOrNull() ?: id

    // ---- Likes -----------------------------------------------------------

    /**
     * Likes a post: direct Supabase REST insert into post_likes
     * {post_id, device_id} with the anon key. A 409 means the
     * unique (post_id, device_id) row already exists — the tap already
     * counted — so it is swallowed, not thrown.
     */
    suspend fun likePost(postId: String, deviceId: String) = withContext(Dispatchers.IO) {
        try {
            supabasePost(
                "post_likes",
                JSONObject().put("post_id", postIdJson(postId)).put("device_id", deviceId),
            )
        } catch (e: IllegalStateException) {
            if (!e.message.orEmpty().contains("409")) throw e
        }
    }

    /**
     * Unlikes a post: anon cannot DELETE, so this POSTs to the posts
     * site's /api/engage route — POST [ENGAGE_API_URL] with JSON
     * {action:"unlike", post_id, device_id} — which deletes the row with
     * the server-side service key. No auth headers: the route is public
     * and the device id is the only proof of ownership.
     */
    suspend fun unlikePost(postId: String, deviceId: String) = withContext(Dispatchers.IO) {
        val json = JSONObject()
            .put("action", "unlike")
            .put("post_id", postIdJson(postId))
            .put("device_id", deviceId)
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val conn = open(ENGAGE_API_URL).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        conn.outputStream.use { it.write(bytes) }
        val body = readBody(conn)
        checkOk(conn, body)
    }

    /**
     * The ids of [postIds] this device already liked — one query for the
     * whole list: GET post_likes?select=post_id&device_id=eq.<device>
     * &post_id=in.(1,2,…). Returns an empty set (no network call) when
     * [postIds] is empty.
     */
    suspend fun fetchLikedPostIds(deviceId: String, postIds: List<String>): Set<String> =
        withContext(Dispatchers.IO) {
            if (postIds.isEmpty()) return@withContext emptySet<String>()
            val encodedDevice = URLEncoder.encode(deviceId, "UTF-8")
            val inList = postIds.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
            val body = supabaseGet(
                "post_likes?select=post_id&device_id=eq.$encodedDevice&post_id=in.($inList)",
            )
            val out = HashSet<String>()
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.opt("post_id")?.toString()?.takeIf { it.isNotBlank() }?.let { out += it }
            }
            out
        }

    // ---- Comments --------------------------------------------------------

    data class PostComment(
        val id: String,
        val authorName: String,
        val body: String,
        val pinned: Boolean,
        /** Raw date string as the server sent it (ISO-8601 expected); may be blank. */
        val createdAtRaw: String,
    )

    private fun parseComment(obj: JSONObject): PostComment? {
        val id = obj.opt("id")?.toString().orEmpty()
        val body = obj.optString("body").trim()
            .ifBlank { obj.optString("content").trim() }
            .ifBlank { obj.optString("text").trim() }
        if (id.isBlank() && body.isBlank()) return null
        return PostComment(
            id = id,
            authorName = obj.optString("author_name").trim()
                .ifBlank { obj.optString("author").trim() },
            body = body,
            pinned = obj.optBoolean("pinned", false),
            createdAtRaw = obj.optString("created_at").trim()
                .ifBlank { obj.optString("createdAt").trim() }
                .ifBlank { obj.optString("date").trim() },
        )
    }

    /**
     * Comments for a post: GET post_comments?select=id,author_name,body,
     * pinned,created_at&post_id=eq.<id>&order=pinned.desc,created_at.asc —
     * the pinned comment (set on the website /admin) comes FIRST, then
     * oldest-first. No admin UI lives in the app: pinning happens only on
     * the website.
     */
    suspend fun fetchComments(postId: String): List<PostComment> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(postId, "UTF-8")
        val body = supabaseGet(
            "post_comments?select=id,author_name,body,pinned,created_at" +
                "&post_id=eq.$encoded&order=pinned.desc,created_at.asc&limit=500",
        )
        val out = ArrayList<PostComment>()
        val arr = JSONArray(body)
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { parseComment(it) }?.let { out += it }
        }
        out
    }

    /**
     * Posts a comment: direct Supabase REST insert into post_comments
     * {post_id, author_name, body, device_id} with the anon key. Returns
     * the stored row (with its id and created_at), or null when the
     * server returned no representation.
     */
    suspend fun insertComment(
        postId: String,
        authorName: String,
        body: String,
        deviceId: String,
    ): PostComment? = withContext(Dispatchers.IO) {
        val json = JSONObject()
            .put("post_id", postIdJson(postId))
            .put("author_name", authorName)
            .put("body", body)
            .put("device_id", deviceId)
        val response = supabasePost("post_comments", json)
        val arr = runCatching { JSONArray(response) }.getOrNull() ?: return@withContext null
        if (arr.length() == 0) return@withContext null
        arr.optJSONObject(0)?.let { parseComment(it) }
    }

    // ---- Share -----------------------------------------------------------

    /**
     * The live latest-version APK link, fetched at share time from the
     * updates site — GET <updates-site>/api/version, field `apkUrl` —
     * exactly the endpoint [ForcedUpdate.check] reads. Returns null on
     * ANY failure (offline, bad answer, blank apkUrl): the caller falls
     * back to the updates site URL, never to a hardcoded version link.
     * Never throws.
     */
    suspend fun fetchLatestApkUrl(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(ForcedUpdate.BASE_URL.trimEnd('/') + "/api/version").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return@runCatching null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(body).optString("apkUrl").takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
