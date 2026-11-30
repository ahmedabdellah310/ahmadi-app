package io.github.sammynashed.emran.data.posts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import io.github.sammynashed.emran.data.posts.PostsConfig.POSTS_API_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Posts feed: what Ahmed publishes on the posts site, read from
 * GET [POSTS_API_URL] with a plain HttpURLConnection — the same
 * no-new-dependency approach as the help chat (HelpChatApi) and the
 * radio list (MediaScreens.cachedApi), whose SharedPreferences cache
 * pattern this file copies: the last good response is saved, so the
 * page still opens when the site is slow or the phone is offline.
 *
 * The parser is deliberately tolerant because the posts site is being
 * built in parallel: it accepts a bare JSON array, or an object with a
 * "posts" / "data" array, and per post it accepts title/content/body/
 * text, created_at/date/createdAt, and media as an array of
 * {type, url} objects, a single media_url + media_type pair, or
 * image_url / video_url / audio_url fields. A media item without a
 * type is classified from its URL extension.
 */
enum class PostMediaKind { IMAGE, VIDEO, AUDIO, LINK }

data class PostMedia(val kind: PostMediaKind, val url: String)

data class Post(
    val id: String,
    val title: String,
    val body: String,
    /** Raw date string as the server sent it (ISO-8601 expected); may be blank. */
    val createdAtRaw: String,
    val media: List<PostMedia> = emptyList(),
    /**
     * Engagement counts, enriched by the posts site (/api/posts adds
     * like_count / comment_count). optInt with a 0 default, so a post
     * from an older response without the fields still parses.
     */
    val likeCount: Int = 0,
    val commentCount: Int = 0,
)

private const val CACHE_PREFS = "ahmadi_posts_cache"
private const val CACHE_KEY_JSON = "posts_json"
private const val CACHE_KEY_AT = "posts_json_at"
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 20_000

/** The media kind for a URL, from its extension — Maknouni classifies the same way. */
fun guessMediaKind(url: String): PostMediaKind {
    val lower = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".svg") ||
            lower.contains("ibb.co") || lower.contains("postimg.cc") -> PostMediaKind.IMAGE
        lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".webm") ||
            lower.endsWith(".mkv") || lower.endsWith(".m3u8") -> PostMediaKind.VIDEO
        lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".ogg") ||
            lower.endsWith(".opus") || lower.endsWith(".wav") || lower.endsWith(".aac") ||
            lower.endsWith(".amr") -> PostMediaKind.AUDIO
        else -> PostMediaKind.LINK
    }
}

private fun kindFromType(type: String?, url: String): PostMediaKind = when (type?.lowercase()) {
    "image", "photo", "picture" -> PostMediaKind.IMAGE
    "video" -> PostMediaKind.VIDEO
    "audio", "voice", "sound" -> PostMediaKind.AUDIO
    else -> guessMediaKind(url)
}

private fun parseMedia(obj: JSONObject): List<PostMedia> {
    val out = ArrayList<PostMedia>()
    val arr = obj.optJSONArray("media")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            when (item) {
                is JSONObject -> {
                    val url = item.optString("url").trim()
                    if (url.isNotBlank()) out += PostMedia(kindFromType(item.optString("type").ifBlank { null }, url), url)
                }
                is String -> if (item.isNotBlank()) out += PostMedia(guessMediaKind(item), item)
            }
        }
    }
    if (out.isEmpty()) {
        // Single-media shapes: media_url + media_type, or one field per kind.
        val singleUrl = obj.optString("media_url").trim()
        if (singleUrl.isNotBlank()) {
            out += PostMedia(kindFromType(obj.optString("media_type").ifBlank { null }, singleUrl), singleUrl)
        } else {
            val image = obj.optString("image_url").trim()
            if (image.isNotBlank()) out += PostMedia(PostMediaKind.IMAGE, image)
            val video = obj.optString("video_url").trim()
            if (video.isNotBlank()) out += PostMedia(PostMediaKind.VIDEO, video)
            val audio = obj.optString("audio_url").trim().ifBlank { obj.optString("voice_url").trim() }
            if (audio.isNotBlank()) out += PostMedia(PostMediaKind.AUDIO, audio)
        }
    }
    return out
}

private fun parsePost(obj: JSONObject): Post? {
    val id = obj.optString("id").trim().ifBlank { obj.optString("_id").trim() }
    val title = obj.optString("title").trim()
    val body = obj.optString("content").trim()
        .ifBlank { obj.optString("body").trim() }
        .ifBlank { obj.optString("text").trim() }
    val createdAt = obj.optString("created_at").trim()
        .ifBlank { obj.optString("createdAt").trim() }
        .ifBlank { obj.optString("date").trim() }
    if (id.isBlank() && title.isBlank() && body.isBlank()) return null
    return Post(
        id = id.ifBlank { (title + createdAt).hashCode().toString() },
        title = title,
        body = body,
        createdAtRaw = createdAt,
        media = parseMedia(obj),
        likeCount = if (obj.has("like_count")) obj.optInt("like_count") else obj.optInt("likes", 0),
        commentCount = if (obj.has("comment_count")) obj.optInt("comment_count") else obj.optInt("comments", 0),
    )
}

/** Parses a response body into posts; throws on malformed JSON so the caller keeps the cache. */
fun parsePostsJson(raw: String): List<Post> {
    val trimmed = raw.trim()
    val arr: JSONArray = if (trimmed.startsWith("[")) {
        JSONArray(trimmed)
    } else {
        val root = JSONObject(trimmed)
        root.optJSONArray("posts") ?: root.optJSONArray("data")
            ?: throw IllegalStateException("No posts array in response")
    }
    val out = ArrayList<Post>()
    for (i in 0 until arr.length()) {
        arr.optJSONObject(i)?.let { parsePost(it) }?.let { out += it }
    }
    return out
}

/** Last successfully fetched list, or null when nothing was ever saved. */
fun readCachedPosts(context: Context): List<Post>? {
    val raw = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        .getString(CACHE_KEY_JSON, null) ?: return null
    return runCatching { parsePostsJson(raw) }.getOrNull()
}

/** When the cached list was saved, epoch millis, or 0 when there is no cache. */
fun cachedPostsAtMs(context: Context): Long =
    context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).getLong(CACHE_KEY_AT, 0L)

/**
 * Fetches the list from the posts site. Returns the fresh list and saves
 * the raw response as the new cache (only a parseable response replaces
 * it). Throws on transport or HTTP errors — the caller keeps showing
 * the cached list instead.
 */
suspend fun fetchPosts(context: Context): List<Post> = withContext(Dispatchers.IO) {
    val conn = (URL(POSTS_API_URL).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        setRequestProperty("Accept", "application/json")
    }
    val code = conn.responseCode
    val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    if (code !in 200..299) throw IllegalStateException("HTTP $code")
    val posts = parsePostsJson(body)
    context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).edit()
        .putString(CACHE_KEY_JSON, body)
        .putLong(CACHE_KEY_AT, System.currentTimeMillis())
        .apply()
    posts
}

/**
 * One audio clip at a time for the whole posts screen — the same shape
 * as MediaScreens.RadioPlayer (a single shared MediaPlayer, state
 * reported through an onChange callback the screen uses to recompose).
 * Stops when the screen leaves (the screen calls [stop]).
 */
object PostsAudioPlayer {
    @Volatile private var mp: MediaPlayer? = null
    @Volatile var current: String? = null
        private set
    /** "" | loading | playing | paused | error */
    @Volatile var state: String = ""
        private set

    val positionMs: Int get() = runCatching { mp?.currentPosition ?: 0 }.getOrDefault(0)
    val durationMs: Int get() = runCatching { mp?.duration ?: 0 }.getOrDefault(0)

    fun toggle(url: String, onChange: () -> Unit) {
        if (current == url && state == "playing") {
            runCatching { mp?.pause() }
            state = "paused"; onChange(); return
        }
        if (current == url && state == "paused") {
            runCatching { mp?.start() }
            state = "playing"; onChange(); return
        }
        stop()
        current = url; state = "loading"; onChange()
        try {
            val m = MediaPlayer()
            m.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            m.setDataSource(url)
            m.setOnPreparedListener { if (mp === it) { it.start(); state = "playing"; onChange() } }
            m.setOnCompletionListener { if (mp === m) { state = ""; current = null; onChange() } }
            m.setOnErrorListener { _, _, _ -> if (mp === m) { state = "error"; onChange() }; true }
            mp = m
            m.prepareAsync()
        } catch (e: Exception) {
            state = "error"; onChange()
        }
    }

    fun stop() {
        runCatching { mp?.stop() }
        runCatching { mp?.release() }
        mp = null; current = null; state = ""
    }

    fun seekTo(ms: Int) {
        runCatching { mp?.seekTo(ms) }
    }
}
