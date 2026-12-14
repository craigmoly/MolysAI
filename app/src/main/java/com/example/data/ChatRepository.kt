package com.example.data

import com.example.data.local.MessageEntity
import com.example.data.local.MolysDao
import com.example.data.local.ThreadEntity
import com.example.data.local.ThreadWithMessages
import com.example.model.AttachedFile
import com.example.model.ChatMessage
import com.example.model.ChatMode
import com.example.model.ChatThread
import com.example.model.ImageAttachment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ChatRepository(private val dao: MolysDao) {
    private val json = Json { ignoreUnknownKeys = true }

    val threads: Flow<List<ChatThread>> = dao.observeThreads().map { rows ->
        rows.map { it.toDomain() }
            .filter { it.messages.isNotEmpty() }
    }

    suspend fun getAllThreadsOnce(): List<ChatThread> {
        return dao.getAllThreadsOnce()
            .map { it.toDomain() }
            .filter { it.messages.isNotEmpty() }
    }

    suspend fun saveThread(thread: ChatThread) {
        val threadEntity = ThreadEntity(
            id = thread.id,
            title = thread.title.ifBlank { "New chat" },
            updatedAt = thread.updatedAt
        )
        val messageEntities = thread.messages.map { it.toEntity(thread.id) }
        dao.saveThread(threadEntity, messageEntities)
    }

    suspend fun insertThreads(threads: List<ChatThread>) {
        val batch = threads.map { thread ->
            ThreadEntity(
                id = thread.id,
                title = thread.title.ifBlank { "New chat" },
                updatedAt = thread.updatedAt
            ) to thread.messages.map { it.toEntity(thread.id) }
        }
        dao.insertThreadsBatch(batch)
    }

    suspend fun deleteThread(threadId: String) {
        dao.deleteThread(threadId)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    private fun ThreadWithMessages.toDomain(): ChatThread {
        return ChatThread(
            id = thread.id,
            title = thread.title,
            updatedAt = thread.updatedAt,
            messages = messages.sortedBy { it.createdAt }.map { it.toDomain() }
        )
    }

    private fun MessageEntity.toDomain(): ChatMessage {
        val attachment = attachmentJson?.let {
            runCatching { json.decodeFromString<ImageAttachment>(it) }.getOrNull()
        }
        val files = filesJson?.let {
            runCatching { json.decodeFromString<List<AttachedFile>>(it) }.getOrNull()
        }.orEmpty()
        val sources = sourcesJson?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        }.orEmpty()
        return ChatMessage(
            id = id,
            role = role,
            content = content,
            mode = ChatMode.fromWire(mode),
            attachment = attachment,
            files = files,
            imageUrl = imageUrl,
            appHtml = appHtml,
            appTruncated = appTruncated,
            appDropped = appDropped,
            imageDropped = imageDropped,
            failed = failed,
            sources = sources,
            createdAt = createdAt
        )
    }

    private fun ChatMessage.toEntity(threadId: String): MessageEntity {
        return MessageEntity(
            id = id,
            threadId = threadId,
            role = role,
            content = content,
            mode = mode?.wireName,
            attachmentJson = attachment?.let { json.encodeToString(it) },
            filesJson = if (files.isEmpty()) null else json.encodeToString(files),
            imageUrl = imageUrl,
            appHtml = appHtml,
            appTruncated = appTruncated,
            appDropped = appDropped,
            imageDropped = imageDropped,
            failed = failed,
            sourcesJson = if (sources.isEmpty()) null else json.encodeToString(sources),
            createdAt = createdAt
        )
    }
}
