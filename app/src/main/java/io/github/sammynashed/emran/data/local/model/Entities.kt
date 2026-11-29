package io.github.sammynashed.emran.data.local.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "prayer_offsets")
data class PrayerOffset(
    @PrimaryKey val prayerKey: String, // e.g. "FAJR", "SUNRISE", "DHUHR", "ASR", "MAGHRIB", "ISHA"
    val offsetMinutes: Int
)

@Entity(tableName = "custom_tasbeehs")
data class CustomTasbeeh(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val textArabic: String,
    val textTransliteration: String,
    val count: Int,
    val target: Int = 33,
    val colorHex: String = "#FF64B5F6"
)

/**
 * One «مساعد الأحمدي AI» chat message, cached locally. Room is the screen's
 * source of truth (cache-first: the list shows instantly, then the 2 s poll
 * revalidates it against Supabase). A row with [remoteId] == null has not
 * reached the server yet — it is still in the outbox and shows a clock.
 * [hiddenLocally] is delete-for-me; [pinnedLocally] is a local-only pin.
 * [voiceDurationSec] is local-only: on the server a voice message keeps its
 * length in seconds in `content` (plain digits).
 */
@Entity(tableName = "help_chat_messages")
data class HelpChatMessageEntity(
    @PrimaryKey val localId: String,
    val remoteId: String?,
    val sessionKey: String,
    val direction: String, // 'user' | 'bot'
    val kind: String, // 'text' | 'image' | 'voice'
    val content: String,
    val mediaUrl: String?,
    val localMediaPath: String?,
    val replyToId: String?,
    val reactionsJson: String,
    val deletedForJson: String,
    val deletedForEveryone: Boolean,
    val hiddenLocally: Boolean,
    val pinnedLocally: Boolean,
    val voiceDurationSec: Int,
    val status: String, // 'pending' | 'processing' | 'answered' (+ local-only 'failed')
    val createdAt: Long,
)
