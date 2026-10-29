package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE title LIKE '%' || :query || '%' ORDER BY isPinned DESC, updatedAt DESC")
    fun searchConversations(query: String): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET title = :newTitle, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameConversation(id: String, newTitle: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun getMessagesForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesSnapshot(conversationId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Update
    suspend fun updateMessage(message: MessageEntity)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()
}

@Dao
interface TaskHistoryDao {
    @Query("SELECT * FROM task_history ORDER BY startedAt DESC")
    fun getAllTasks(): Flow<List<TaskHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskHistoryEntity)

    @Query("DELETE FROM task_history")
    suspend fun clearTaskHistory()
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        TaskHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun taskHistoryDao(): TaskHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: NovaDatabase? = null

        fun getInstance(context: Context): NovaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    "nova_command_center.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class NovaRepository(private val db: NovaDatabase) {
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().getAllConversations()
    val tasks: Flow<List<TaskHistoryEntity>> = db.taskHistoryDao().getAllTasks()

    fun getMessages(conversationId: String): Flow<List<MessageEntity>> =
        db.messageDao().getMessagesForConversation(conversationId)

    suspend fun getMessagesSnapshot(conversationId: String): List<MessageEntity> =
        db.messageDao().getMessagesSnapshot(conversationId)

    suspend fun getMessageById(messageId: String): MessageEntity? =
        db.messageDao().getMessageById(messageId)

    suspend fun upsertConversation(conversation: ConversationEntity) =
        db.conversationDao().upsertConversation(conversation)

    suspend fun renameConversation(id: String, newTitle: String) =
        db.conversationDao().renameConversation(id, newTitle)

    suspend fun deleteConversation(id: String) {
        db.messageDao().deleteMessagesForConversation(id)
        db.conversationDao().deleteConversation(id)
    }

    suspend fun upsertMessage(message: MessageEntity) {
        db.messageDao().upsertMessage(message)
        db.conversationDao().touchConversation(message.conversationId, message.timestamp)
    }

    suspend fun upsertTask(task: TaskHistoryEntity) =
        db.taskHistoryDao().upsertTask(task)

    suspend fun clearTaskHistory() =
        db.taskHistoryDao().clearTaskHistory()

    suspend fun eraseAllLocalData() {
        db.messageDao().deleteAllMessages()
        db.conversationDao().deleteAllConversations()
        db.taskHistoryDao().clearTaskHistory()
    }
}
