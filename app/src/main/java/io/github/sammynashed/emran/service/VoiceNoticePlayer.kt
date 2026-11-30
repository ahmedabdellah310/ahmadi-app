package io.github.sammynashed.emran.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Speaks "اقتربت صلاة X" out loud from a bundled recording; device TTS is only the fallback.
 *
 * v2.6.2: the clip plays FIRST. One beautiful pre-recorded voice (deep, warm) says the
 * phrase, identical on every phone. Before, device TTS spoke first and sounded different
 * on every phone — often robotic, sometimes silent — which is why the notice sounded bad.
 *
 * Why this exists as its own player (v2.3.23): the old code did the whole thing inside
 * [PrayerAlarmReceiver.onReceive] with only a `goAsync()` + a main-thread [Handler] behind it.
 * That dies silently on a real phone, for four separate reasons, all fixed here:
 *
 * 1. No foreground service and no wake lock. The countdown alarm fires while the phone is
 *    idle / dozing (15 min before the prayer, screen off). The TTS engine is bound over IPC
 *    and its `onInit` can take seconds; meanwhile the system may freeze or kill the cached
 *    process the moment `onReceive` returns, so `onInit` never arrives and nothing speaks.
 *    The adhan itself already solved this with [AdhanKeepAliveService] (its comment says
 *    exactly that: without a foreground service HyperOS/Android freeze or kill cached apps).
 *    This player holds a partial wake lock for the whole utterance, and its normal host is
 *    [VoiceNoticeService], a foreground service — the same pattern as the adhan.
 * 2. Silent TTS failures. The old code ignored the return value of `speak()` (ERROR = the
 *    engine refused), and its `onError` just finished quietly instead of falling back to the
 *    clip. TTS is now only the fallback when the clip cannot play, and every TTS failure —
 *    init error, `speak()` ERROR, `onError`, no `onStart` within 3 s — ends the run
 *    (the clip was already tried, so there is nothing left to fall back to).
 * 3. "Arabic available" that is not. `setLanguage(Locale("ar"))` can return SUCCESS on phones
 *    with no Arabic voice data installed; the engine then calls `onDone` having spoken
 *    nothing. Now the installed voices are checked for an `ar` voice, and an utterance that
 *    "finishes" suspiciously fast (< 500 ms for a ~2 s phrase) is treated as silence and
 *    falls back to the clip.
 * 4. Wrong audio stream. The old code used `USAGE_NOTIFICATION_EVENT`, i.e. the notification
 *    stream: silent mode, vibrate, Do Not Disturb or a zero notification volume swallow it.
 *    The notice is an alarm-like alert, so — like the adhan — it now uses `USAGE_ALARM`.
 *
 * The fallback chain is total: bundled clip → device TTS → give up (logged). No path ends in
 * silence without the clip having been attempted first, and `onFinished` fires exactly once.
 */
object VoiceNoticePlayer {

    private const val TAG = "VoiceNotice"

    /** One notice at a time: a second trigger while one is playing is dropped, never overlapped. */
    private val playing = AtomicBoolean(false)

    private val ARABIC_NAMES = mapOf(
        "Fajr" to "الفجر",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء",
    )

    /** Accepts an English key ("Isha"), an Arabic name ("العشاء"), or anything else (→ "Isha"). */
    fun prayerKey(name: String): String {
        if (name in ARABIC_NAMES) return name
        ARABIC_NAMES.entries.firstOrNull { it.value == name }?.let { return it.key }
        return "Isha"
    }

    fun arabicName(prayerName: String): String = ARABIC_NAMES[prayerKey(prayerName)] ?: "الصلاة"

    /**
     * Plays "اقتربت صلاة X" for [prayerName] (English key or Arabic name) and calls
     * [onFinished] exactly once when the sound ends, fails over, or times out.
     * Safe to call from a receiver, a service, or an activity: it acquires its own
     * partial wake lock and releases it in every exit path.
     */
    fun play(context: Context, prayerName: String, onFinished: () -> Unit = {}) {
        if (!playing.compareAndSet(false, true)) {
            android.util.Log.d(TAG, "already playing; dropping duplicate notice for $prayerName")
            onFinished()
            return
        }
        val app = context.applicationContext
        val key = prayerKey(prayerName)
        val text = "اقتربت صلاة ${arabicName(key)}"
        val h = Handler(Looper.getMainLooper())

        var tts: TextToSpeech? = null
        var clip: MediaPlayer? = null
        var focusRequest: AudioFocusRequest? = null
        var wakeLock: PowerManager.WakeLock? = null
        var speakStartedAt = 0L
        var speakStarted = false
        val clipStarted = AtomicBoolean(false)
        /** True while the bundled clip is actually sounding; guards the TTS fallback from speaking over it. */
        val clipActive = AtomicBoolean(false)
        /** The TTS fallback runs at most once per notice. */
        val ttsTried = AtomicBoolean(false)
        val finished = AtomicBoolean(false)

        fun finishOnce() {
            if (!finished.compareAndSet(false, true)) return
            h.removeCallbacksAndMessages(null)
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            runCatching { clip?.release() }
            clip = null
            focusRequest?.let { req ->
                runCatching {
                    (app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.abandonAudioFocusRequest(req)
                }
            }
            focusRequest = null
            runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
            wakeLock = null
            playing.set(false)
            runCatching { onFinished() }
        }

        // The CPU must stay awake until the utterance is done: the alarm fires while dozing.
        // (Needs the WAKE_LOCK permission, declared in AndroidManifest.xml; it is a normal permission.)
        runCatching {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "io.github.sammynashed.emran:voice-notice",
            ).apply { acquire(20_000L) }
        }.onFailure { android.util.Log.w(TAG, "could not take a wake lock; the notice plays without it", it) }

        // A short, ducking focus request, like the adhan's: the notice is heard over music, politely.
        runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs).build()
                    .also { am.requestAudioFocus(it) }
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }

        // Total watchdog: whatever happens, everything is released and the host is told. The
        // phrase is ~2 s and the clip is ~2 s, so 15 s can only fire when something is stuck.
        h.postDelayed({ finishOnce() }, 15_000L)

        // NOTE: declared BEFORE playClip() on purpose — Kotlin local functions
        // cannot be called before their declaration point.
        /**
         * Device TTS — the fallback only, used when the bundled clip cannot play.
         * Same guards as before (an Arabic voice must really exist; a suspiciously
         * fast "finish" counts as silence). If TTS fails too, the run ends — the
         * clip was already tried, so there is nothing left to fall back to.
         */
        fun speakWithTts() {
            if (!ttsTried.compareAndSet(false, true)) return
            if (finished.get()) return
            try {
                tts = TextToSpeech(app) { status ->
                    if (finished.get()) return@TextToSpeech
                    val t = tts
                    if (clipActive.get()) {
                        // The clip is sounding after all: never speak over it.
                        runCatching { t?.shutdown() }
                        return@TextToSpeech
                    }
                    if (status != TextToSpeech.SUCCESS || t == null) {
                        android.util.Log.w(TAG, "TTS init failed ($status); nothing left to play")
                        finishOnce()
                        return@TextToSpeech
                    }
                    if (t.isLanguageAvailable(Locale("ar")) < 0) {
                        android.util.Log.w(TAG, "no Arabic TTS data; nothing left to play")
                        finishOnce()
                        return@TextToSpeech
                    }
                    val langResult = t.setLanguage(Locale("ar"))
                    if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                        langResult == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        android.util.Log.w(TAG, "Arabic TTS not supported ($langResult); nothing left to play")
                        finishOnce()
                        return@TextToSpeech
                    }
                    // setLanguage can still claim success with no Arabic voice installed; the engine
                    // then "speaks" nothing and calls onDone. Check the installed voices for real.
                    val voices = runCatching { t.voices }.getOrNull()
                    if (voices != null && voices.isNotEmpty() && voices.none { it.locale?.language == "ar" }) {
                        android.util.Log.w(TAG, "no Arabic voice installed; nothing left to play")
                        finishOnce()
                        return@TextToSpeech
                    }
                    t.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {
                            speakStarted = true
                            speakStartedAt = SystemClock.elapsedRealtime()
                        }

                        override fun onError(id: String?) {
                            if (clipActive.get()) return // the clip owns the finish
                            android.util.Log.w(TAG, "TTS error; nothing left to play")
                            h.post { finishOnce() }
                        }

                        override fun onDone(id: String?) {
                            if (clipActive.get()) return // the clip owns the finish
                            // A ~2 s phrase that "finishes" in under half a second produced no audio.
                            val took = if (speakStarted) SystemClock.elapsedRealtime() - speakStartedAt else 0L
                            if (!speakStarted || took < 500L) {
                                android.util.Log.w(TAG, "TTS finished silently (${took}ms); nothing left to play")
                                h.post { finishOnce() }
                            } else {
                                h.post { finishOnce() }
                            }
                        }
                    })
                    val speakResult = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "near")
                    if (speakResult == TextToSpeech.ERROR) {
                        android.util.Log.w(TAG, "speak() refused; nothing left to play")
                        finishOnce()
                        return@TextToSpeech
                    }
                    // The engine accepted the text but never starts (stuck engine): don't hang.
                    h.postDelayed({ if (!speakStarted && !finished.get()) finishOnce() }, 3_000L)
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "TTS setup failed", e)
                h.post { finishOnce() }
            }
        }

        /**
         * The bundled recording — the PRIMARY voice now (v2.6.2): one beautiful,
         * pre-recorded voice (deep, warm) saying «اقتربت صلاة X», identical on every
         * phone. Device TTS used to speak first and sounded different (often robotic,
         * sometimes silent) on every phone; it is now only the fallback when the
         * clip cannot play.
         */
        fun playClip() {
            if (!clipStarted.compareAndSet(false, true)) return
            runCatching { tts?.shutdown() }
            tts = null
            val resId = app.resources.getIdentifier("near_${key.lowercase(Locale.US)}", "raw", app.packageName)
            if (resId == 0) {
                android.util.Log.e(TAG, "no bundled clip near_$key; falling back to TTS")
                h.post { speakWithTts() }
                return
            }
            try {
                val afd = app.resources.openRawResourceFd(resId)
                if (afd == null) {
                    android.util.Log.e(TAG, "could not open near_$key; falling back to TTS")
                    h.post { speakWithTts() }
                    return
                }
                clip = MediaPlayer().apply {
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    isLooping = false
                    setOnPreparedListener {
                        runCatching { afd.close() }
                        runCatching { start() }
                        clipActive.set(true)
                    }
                    setOnCompletionListener {
                        clipActive.set(false)
                        h.post { finishOnce() }
                    }
                    setOnErrorListener { _, _, _ ->
                        runCatching { afd.close() }
                        clipActive.set(false)
                        android.util.Log.e(TAG, "near clip failed; falling back to TTS")
                        h.post { speakWithTts() }
                        true
                    }
                    prepareAsync()
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "near clip failed; falling back to TTS", e)
                h.post { speakWithTts() }
            }
        }

        // The bundled clip speaks first; device TTS only if the clip cannot play.
        playClip()
    }
}
