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

    /** Outbox: rows that have not reached the server yet. */
    @Query("SELECT * FROM help_chat_messages WHERE remoteId IS NULL ORDER BY createdAt ASC")
    suspend fun unsent(): List<HelpChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: HelpChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<HelpChatMessageEntity>)
}
