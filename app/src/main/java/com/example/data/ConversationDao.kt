package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val userText: String,
    val jarvisReply: String,
    val timestampMillis: Long,
    val languageCode: String,
    val personalityName: String,
    val categoryName: String,
    val actionTitle: String?,
    val actionSubtitle: String?,
    val actionStatusName: String,
    val hasAttachedImage: Boolean = false
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val content: String,
    val timestampMillis: Long,
    val isCompleted: Boolean
)

@Entity(tableName = "custom_commands")
data class CustomCommandEntity(
    @PrimaryKey val id: String,
    val triggerPhrase: String,
    val actionType: String,
    val actionPayload: String
)

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY timestampMillis DESC LIMIT 100")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(entity: ConversationEntity)

    @Query("UPDATE conversations SET actionStatusName = :statusName WHERE id = :id")
    suspend fun updateActionStatus(id: String, statusName: String)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clearConversations()

    @Query("SELECT * FROM notes ORDER BY timestampMillis DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("UPDATE notes SET isCompleted = :completed WHERE id = :id")
    suspend fun setNoteCompleted(id: String, completed: Boolean)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("DELETE FROM notes")
    suspend fun clearNotes()

    @Query("SELECT * FROM custom_commands ORDER BY triggerPhrase ASC")
    fun observeCustomCommands(): Flow<List<CustomCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCommand(cmd: CustomCommandEntity)

    @Query("DELETE FROM custom_commands WHERE id = :id")
    suspend fun deleteCustomCommand(id: String)
}
