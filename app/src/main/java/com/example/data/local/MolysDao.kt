package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class ThreadWithMessages(
    @Embedded val thread: ThreadEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "threadId"
    )
    val messages: List<MessageEntity>
)

@Dao
interface MolysDao {
    @Transaction
    @Query("SELECT * FROM threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ThreadWithMessages>>

    @Transaction
    @Query("SELECT * FROM threads ORDER BY updatedAt DESC")
    suspend fun getAllThreadsOnce(): List<ThreadWithMessages>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: ThreadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("DELETE FROM messages WHERE threadId = :threadId")
    suspend fun deleteMessagesForThread(threadId: String)

    @Transaction
    suspend fun saveThread(thread: ThreadEntity, messages: List<MessageEntity>) {
        insertThread(thread)
        deleteMessagesForThread(thread.id)
        if (messages.isNotEmpty()) {
            insertMessages(messages)
        }
    }

    @Transaction
    suspend fun insertThreadsBatch(items: List<Pair<ThreadEntity, List<MessageEntity>>>) {
        for ((thread, messages) in items) {
            saveThread(thread, messages)
        }
    }

    @Query("DELETE FROM threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: String)

    @Query("DELETE FROM threads")
    suspend fun clearAll()
}
