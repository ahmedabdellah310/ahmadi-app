package io.github.sammynashed.emran.data.helpchat

import io.github.sammynashed.emran.data.helpchat.HelpChatJson.Remote
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Supabase REST for the help chat (project nusus) plus the media upload routes
 * — the same two endpoints Maknouni's chat uses: Supabase tables for the
 * messages, /api/upload-media for pictures (images go to imgbb, with a
 * server-side key the app never sees). Voice/audio files do NOT go through
 * the server route: they are uploaded DIRECTLY to Cloudinary from the
 * phone, with the same unsigned preset the website uses for voice
 * (cloud kjmsgwpf, preset alahmady_voice) — no API secret or signature
 * lives in the app; the cloud name + preset name are public by design.
 * Plain HttpURLConnection throughout, like the rest of the app; no new
 * dependencies. Every call throws on transport or HTTP errors so the caller
 * (the outbox loop) can retry on the next cycle.
 */
object HelpChatApi {

    const val SUPABASE_URL = "https://xmkqrzuuaylrucvznyew.supabase.co"

    // Publishable anon key for the nusus project (client-safe by design, same as
    // any Supabase-backed app). Baked in as a constant, exactly like the
    // updates-site BASE_URL the app already carries.
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhta3FyenV1YXlscnVjdnpueWV3Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU0Njk3NzgsImV4cCI6MjExMTA0NTc3OH0.1YqjU9d1OpSLudW6Rla4tAH0w8XSZd163C9PQjFdp4o"

    /** The updates site's upload route: multipart field `fileToUpload` -> {success, url}. */
    const val UPLOAD_MEDIA_URL = "https://ahmadi-updates-gamma.vercel.app/api/upload-media"

    /** Cloudinary unsigned voice upload — same endpoint + preset as the
     * website's voice upload (see help-chat.js). The cloud name and the
     * unsigned preset name are public by design; no secret is used here. */
    private const val CLOUDINARY_UPLOAD_URL = "https://api.cloudinary.com/v1_1/kjmsgwpf/auto/upload"
    private const val CLOUDINARY_UPLOAD_PRESET = "alahmady_voice"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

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

    private fun get(path: String): String {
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

    private fun post(path: String, json: JSONObject): String {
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

    private fun patch(path: String, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val conn = open(restUrl(path)).apply {
            requestMethod = "PATCH"
            doOutput = true
            setRequestProperty("apikey", SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Prefer", "return=representation")
        }
        conn.outputStream.use { it.write(bytes) }
        val body = readBody(conn)
        checkOk(conn, body)
    }

    /** The remote session row id for this install's [sessionKey], or null when it does not exist yet. */
    fun findSessionId(sessionKey: String): String? {
        val encoded = URLEncoder.encode(sessionKey, "UTF-8")
        val body = get("help_chat_sessions?select=id&session_key=eq.$encoded")
        val arr = JSONArray(body)
        if (arr.length() == 0) return null
        return arr.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    /** Creates the session row; returns its id. */
    fun createSession(sessionKey: String): String? {
        val body = post("help_chat_sessions", JSONObject().put("session_key", sessionKey))
        val arr = JSONArray(body)
        if (arr.length() == 0) return null
        return arr.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    /** All messages of a session, oldest first. */
    fun fetchMessages(sessionId: String): List<Remote> {
        val body = get(
            "help_chat_messages?select=*&session_id=eq.$sessionId" +
                "&order=created_at.asc&limit=500"
        )
        return HelpChatJson.parseMessages(body)
    }

    /** Inserts one message; returns the row the server stored (with its id and status). */
    fun insertMessage(
        sessionId: String,
        direction: String,
        kind: String,
        content: String,
        mediaUrl: String?,
        replyToId: String?,
    ): Remote? {
        val json = JSONObject()
            .put("session_id", sessionId)
            .put("direction", direction)
            .put("kind", kind)
            .put("content", content)
            .put("status", "pending")
        if (mediaUrl != null) json.put("media_url", mediaUrl)
        if (replyToId != null) json.put("reply_to_id", replyToId)
        val body = post("help_chat_messages", json)
        val arr = JSONArray(body)
        if (arr.length() == 0) return null
        return arr.optJSONObject(0)?.let { HelpChatJson.parseMessage(it) }
    }

    /** Updates one message row (reactions, deleted_for, deleted_for_everyone, status). */
    fun patchMessage(messageId: String, fields: JSONObject) {
        patch("help_chat_messages?id=eq.$messageId", fields)
    }

    /**
     * Uploads a picture or a voice file and returns the public URL, or null
     * when the upload failed (the caller keeps the message queued and
     * retries). Pictures go through the updates site (imgbb). Voice/audio
     * goes DIRECTLY to Cloudinary from the phone, unsigned — the same
     * endpoint + preset the website uses for voice. Chunked resume is the
     * server's job for pictures; the files here are small (pictures are
     * compressed before this call, voice is Opus/AAC).
     */
    fun uploadMedia(file: File, fileName: String): String? {
        return if (isAudio(fileName)) uploadAudioToCloudinary(file, fileName)
        else uploadViaServer(file, fileName)
    }

    private fun isAudio(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".m4a") || lower.endsWith(".ogg") ||
            lower.endsWith(".opus") || lower.endsWith(".mp3") ||
            lower.endsWith(".wav") || lower.endsWith(".aac") ||
            lower.endsWith(".amr") || lower.endsWith(".webm")
    }

    /**
     * Direct unsigned upload to Cloudinary (unsigned preset — no API secret
     * or signature lives in the app). Multipart fields are exactly the
     * website's: `file` (the audio file) + `upload_preset`. The `auto`
     * resource type in the URL lets Cloudinary classify the file itself:
     * the app's .m4a recordings (AAC in MP4, see HelpChatScreen) land as
     * audio/video resources, and .webm/.opus like the website's land the
     * same way. Returns the public `secure_url` from the JSON response —
     * the same String? shape the old upload returned, so no caller changes
     * — or null when the upload failed.
     */
    private fun uploadAudioToCloudinary(file: File, fileName: String): String? {
        val boundary = "----AlahmadyHelpChat${System.currentTimeMillis()}"
        val conn = (URL(CLOUDINARY_UPLOAD_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 120_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
        }
        conn.outputStream.buffered().use { out ->
            fun line(s: String) = out.write((s + "\r\n").toByteArray(Charsets.UTF_8))
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"")
            line("Content-Type: ${guessMime(fileName)}")
            line("")
            FileInputStream(file).use { input -> input.copyTo(out) }
            out.write("\r\n".toByteArray(Charsets.UTF_8))
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"upload_preset\"")
            line("")
            line(CLOUDINARY_UPLOAD_PRESET)
            line("--$boundary--")
        }
        val body = readBody(conn)
        if (conn.responseCode !in 200..299) return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return json.optString("secure_url").takeIf { it.isNotBlank() }
    }

    private fun uploadViaServer(file: File, fileName: String): String? {
        val boundary = "----AlahmadyHelpChat${System.currentTimeMillis()}"
        val conn = (URL(UPLOAD_MEDIA_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 120_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
        }
        conn.outputStream.buffered().use { out ->
            fun line(s: String) = out.write((s + "\r\n").toByteArray(Charsets.UTF_8))
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"fileToUpload\"; filename=\"$fileName\"")
            line("Content-Type: ${guessMime(fileName)}")
            line("")
            FileInputStream(file).use { input -> input.copyTo(out) }
            out.write("\r\n".toByteArray(Charsets.UTF_8))
            line("--$boundary--")
        }
        val body = readBody(conn)
        if (conn.responseCode !in 200..299) return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!json.optBoolean("success", false)) return null
        return json.optString("url").takeIf { it.isNotBlank() }
    }

    private fun guessMime(fileName: String): String = when {
        fileName.endsWith(".jpg", ignoreCase = true) || fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
        fileName.endsWith(".png", ignoreCase = true) -> "image/png"
        fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
        fileName.endsWith(".m4a", ignoreCase = true) -> "audio/mp4"
        fileName.endsWith(".ogg", ignoreCase = true) || fileName.endsWith(".opus", ignoreCase = true) -> "audio/ogg"
        fileName.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
        fileName.endsWith(".wav", ignoreCase = true) -> "audio/wav"
        fileName.endsWith(".aac", ignoreCase = true) -> "audio/aac"
        fileName.endsWith(".amr", ignoreCase = true) -> "audio/amr"
        fileName.endsWith(".webm", ignoreCase = true) -> "audio/webm"
        else -> "application/octet-stream"
    }
}
