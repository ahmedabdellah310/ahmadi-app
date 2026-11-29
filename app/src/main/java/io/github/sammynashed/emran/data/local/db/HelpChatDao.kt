package io.github.sammynashed.emran.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.sammynashed.emran.data.local.model.HelpChatMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HelpChatDao {

    @Query("SELECT * FROM help_chat_messages ORDER BY createdAt ASC")
    fun all(): Flow<List<HelpChatMessageEntity>>

    @Query("SELECT * FROM help_chat_messages WHERE localId = :localId LIMIT 1")
    suspend fun byLocalId(localId: String): HelpChatMessageEntity?

    @Query("SELECT * FROM help_chat_messages WHERE remoteId = :remoteId LIMIT 1")
    suspend fun byRemoteId(remoteId: String): HelpChatMessageEntity?

    /**
     * Outbox: rows that have not reached the server yet. A row marked
     * 'failed' is NOT retried by the loop — it waits for the user to tap it.
     */
    @Query("SELECT * FROM help_chat_messages WHERE remoteId IS NULL AND status != 'failed' ORDER BY createdAt ASC")
    suspend fun unsent(): List<HelpChatMessageEntity>

    /**
     * Local echoes that may be the same message as a server row that just
     * arrived (there is no client-id column, so the match is direction +
     * kind + content + created recently). Used to merge the echo into its
     * server row instead of showing the message twice.
     */
    @Query(
        "SELECT * FROM help_chat_messages WHERE remoteId IS NULL " +
            "AND direction = :direction AND kind = :kind AND content = :content " +
            "AND createdAt >= :sinceMillis ORDER BY createdAt ASC"
    )
    suspend fun findEchoCandidates(
        direction: String,
        kind: String,
        content: String,
        sinceMillis: Long,
    ): List<HelpChatMessageEntity>

    /** Drops extra local rows that carry the same server id (an old race). */
    @Query("DELETE FROM help_chat_messages WHERE remoteId = :remoteId AND localId != :keepLocalId")
    suspend fun deleteDuplicates(remoteId: String, keepLocalId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: HelpChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<HelpChatMessageEntity>)
}
