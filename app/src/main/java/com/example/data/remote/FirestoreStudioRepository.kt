package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.model.AppSettings
import com.example.model.ChatMessage
import com.example.model.ChatThread
import com.example.model.MemoryItem
import com.example.model.VoiceOption
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreStudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(INVALID_ID_CHARS_RE, "_").take(128)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    fun observeProfile(userId: String): Flow<FirestoreUserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        FirestoreUserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeThreads(userId: String): Flow<List<ChatThread>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }

        val threadsQuery = db.collection("users").document(uid)
            .collection("threads")
            .orderBy("clientUpdatedAt", Query.Direction.DESCENDING)
        val messagesQuery = db.collection("users").document(uid)
            .collection("messages")
            .orderBy("clientCreatedAt", Query.Direction.ASCENDING)

        val threadsFlow = threadsQuery.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreThreadDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "users/$uid/threads")
                }
                throw error
            }

        val messagesFlow = messagesQuery.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreMessageDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "users/$uid/messages")
                }
                throw error
            }

        emitAll(
            combine(threadsFlow, messagesFlow) { threadDocs, messageDocs ->
                val messagesByThread = messageDocs.groupBy { it.threadId }
                threadDocs.map { tDoc ->
                    val msgs = messagesByThread[tDoc.id]
                        .orEmpty()
                        .sortedBy { it.clientCreatedAt }
                        .map { it.toDomain() }
                    tDoc.toDomain(msgs)
                }.filter { it.messages.isNotEmpty() }
            }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid != user.uid) return Result.failure(IllegalStateException("User mismatch"))
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            val displayName = user.displayName.orEmpty().trim().take(120)
            val email = user.email?.trim()?.take(320)?.takeIf { it.isNotEmpty() }
            val photoUrl = user.photoUrl?.toString()?.trim()?.take(2048)?.takeIf { it.isNotEmpty() }
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "voice" to VoiceOption.NARRATOR.id,
                    "speakReplies" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email != null) payload["email"] = email
                if (photoUrl != null) payload["photoUrl"] = photoUrl
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updates["email"] = email ?: FieldValue.delete()
                updates["photoUrl"] = photoUrl ?: FieldValue.delete()
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateVoice(userId: String, voice: VoiceOption): Result<Unit> =
        updateProfileFields(userId, mapOf("voice" to voice.id))

    suspend fun updateSpeakReplies(userId: String, enabled: Boolean): Result<Unit> =
        updateProfileFields(userId, mapOf("speakReplies" to enabled))

    suspend fun updateSettings(userId: String, settings: AppSettings): Result<Unit> =
        updateProfileFields(
            userId,
            mapOf(
                "voice" to settings.voice.id,
                "speakReplies" to settings.speakReplies
            )
        )

    suspend fun setActiveThreadId(userId: String, threadId: String?): Result<Unit> {
        val value: Any = if (threadId.isNullOrBlank()) {
            FieldValue.delete()
        } else {
            sanitizeId(threadId)
        }
        return updateProfileFields(userId, mapOf("activeThreadId" to value))
    }

    private suspend fun updateProfileFields(
        userId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val updates = fields.toMutableMap()
            updates["updatedAt"] = FieldValue.serverTimestamp()
            db.document(docPath).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getThreadsOnce(userId: String): Result<List<ChatThread>> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            val threadDocs = db.collection("users").document(uid)
                .collection("threads")
                .orderBy("clientUpdatedAt", Query.Direction.DESCENDING)
                .get()
                .await()
                .toObjects(
                    FirestoreThreadDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            val messageDocs = db.collection("users").document(uid)
                .collection("messages")
                .orderBy("clientCreatedAt", Query.Direction.ASCENDING)
                .get()
                .await()
                .toObjects(
                    FirestoreMessageDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            val grouped = messageDocs.groupBy { it.threadId }
            val threads = threadDocs.map { tDoc ->
                tDoc.toDomain(
                    grouped[tDoc.id].orEmpty().sortedBy { it.clientCreatedAt }.map { it.toDomain() }
                )
            }.filter { it.messages.isNotEmpty() }
            Result.success(threads)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$userId/threads")
            Result.failure(e)
        }
    }

    suspend fun saveThread(userId: String, thread: ChatThread): Result<Unit> {
        val safeThreadId = sanitizeId(thread.id)
        val threadPath = "users/$userId/threads/$safeThreadId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val threadRef = db.collection("users").document(uid)
                .collection("threads").document(safeThreadId)
            val existingThreadSnap = threadRef.get().await()

            val messagesCol = db.collection("users").document(uid).collection("messages")
            val existingMsgSnap = messagesCol.whereEqualTo("threadId", safeThreadId).get().await()
            val existingById = existingMsgSnap.documents.associateBy { it.id }

            val safeTitle = thread.title.trim().ifBlank { "New chat" }.take(120)
            val safeUpdatedAt = maxOf(0L, thread.updatedAt)

            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

            if (!existingThreadSnap.exists()) {
                val createThread = mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "clientUpdatedAt" to safeUpdatedAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ops.add { batch -> batch.set(threadRef, createThread) }
            } else {
                val updateThread = mapOf(
                    "title" to safeTitle,
                    "clientUpdatedAt" to safeUpdatedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ops.add { batch -> batch.update(threadRef, updateThread) }
            }

            val desiredIds = HashSet<String>()
            for (msg in thread.messages) {
                val safeMsgId = sanitizeId(msg.id)
                desiredIds.add(safeMsgId)
                val msgRef = messagesCol.document(safeMsgId)
                val existingDoc = existingById[safeMsgId]
                if (existingDoc == null) {
                    val createPayload = buildCreateMessagePayload(uid, safeThreadId, msg)
                    ops.add { batch -> batch.set(msgRef, createPayload) }
                } else if (messageNeedsUpdate(existingDoc, msg)) {
                    val updatePayload = buildUpdateMessagePayload(msg)
                    ops.add { batch -> batch.update(msgRef, updatePayload) }
                }
            }

            existingById.forEach { (existingId, docSnap) ->
                if (existingId !in desiredIds) {
                    ops.add { batch -> batch.delete(docSnap.reference) }
                }
            }

            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, threadPath)
            Result.failure(e)
        }
    }

    suspend fun insertThreads(userId: String, threads: List<ChatThread>): Result<Unit> {
        for (thread in threads) {
            val res = saveThread(userId, thread)
            if (res.isFailure) return res
        }
        return Result.success(Unit)
    }

    suspend fun deleteThread(userId: String, threadId: String): Result<Unit> {
        val safeThreadId = sanitizeId(threadId)
        val threadPath = "users/$userId/threads/$safeThreadId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }

            val userRef = db.collection("users").document(uid)
            val msgs = userRef.collection("messages")
                .whereEqualTo("threadId", safeThreadId)
                .get()
                .await()

            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            msgs.documents.forEach { doc ->
                ops.add { batch -> batch.delete(doc.reference) }
            }
            ops.add { batch -> batch.delete(userRef.collection("threads").document(safeThreadId)) }

            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, threadPath)
            Result.failure(e)
        }
    }

    suspend fun clearAll(userId: String): Result<Unit> {
        val basePath = "users/$userId/threads"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }

            val userRef = db.collection("users").document(uid)
            val msgs = userRef.collection("messages").get().await()
            val threads = userRef.collection("threads").get().await()

            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            msgs.documents.forEach { doc ->
                ops.add { batch -> batch.delete(doc.reference) }
            }
            threads.documents.forEach { doc ->
                ops.add { batch -> batch.delete(doc.reference) }
            }
            ops.add { batch ->
                batch.update(
                    userRef,
                    mapOf(
                        "activeThreadId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, basePath)
            Result.failure(e)
        }
    }

    private suspend fun commitOpsInChunks(
        ops: List<(com.google.firebase.firestore.WriteBatch) -> Unit>
    ) {
        if (ops.isEmpty()) return
        ops.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().await()
        }
    }

    private fun buildCreateMessagePayload(
        uid: String,
        safeThreadId: String,
        msg: ChatMessage
    ): Map<String, Any> {
        val normalized = normalizeMessageForCloud(msg)
        val map = mutableMapOf<String, Any>(
            "userId" to uid,
            "threadId" to safeThreadId,
            "role" to (if (normalized.role == "assistant") "assistant" else "user"),
            "content" to normalized.content.take(100_000),
            "files" to normalized.files.take(24).map { f ->
                mapOf(
                    "name" to f.name.take(255),
                    "text" to f.text.take(14_000),
                    "truncated" to f.truncated
                )
            },
            "appTruncated" to normalized.appTruncated,
            "appDropped" to normalized.appDropped,
            "imageDropped" to normalized.imageDropped,
            "failed" to normalized.failed,
            "sources" to normalized.sources.take(8).map { it.take(2048) },
            "clientCreatedAt" to maxOf(0L, normalized.createdAt),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        normalized.mode?.wireName?.let { map["mode"] = it }
        normalized.attachment?.let { att ->
            if (att.name.isNotBlank()) {
                map["attachmentName"] = att.name.take(255)
            }
            if (att.dataUrl.isNotBlank() && att.dataUrl.length <= 800_000) {
                map["attachmentDataUrl"] = att.dataUrl
            }
        }
        normalized.imageUrl?.takeIf { it.isNotBlank() }?.let { map["imageUrl"] = it }
        normalized.appHtml?.takeIf { it.isNotBlank() }?.let { map["appHtml"] = it }
        return map
    }

    private fun buildUpdateMessagePayload(msg: ChatMessage): Map<String, Any> {
        val normalized = normalizeMessageForCloud(msg)
        val map = mutableMapOf<String, Any>(
            "content" to normalized.content.take(100_000),
            "files" to normalized.files.take(24).map { f ->
                mapOf(
                    "name" to f.name.take(255),
                    "text" to f.text.take(14_000),
                    "truncated" to f.truncated
                )
            },
            "appTruncated" to normalized.appTruncated,
            "appDropped" to normalized.appDropped,
            "imageDropped" to normalized.imageDropped,
            "failed" to normalized.failed,
            "sources" to normalized.sources.take(8).map { it.take(2048) },
            "updatedAt" to FieldValue.serverTimestamp()
        )
        map["mode"] = normalized.mode?.wireName ?: FieldValue.delete()
        val attName = normalized.attachment?.name?.takeIf { it.isNotBlank() }?.take(255)
        val attData = normalized.attachment?.dataUrl?.takeIf { it.isNotBlank() && it.length <= 800_000 }
        map["attachmentName"] = attName ?: FieldValue.delete()
        map["attachmentDataUrl"] = attData ?: FieldValue.delete()
        map["imageUrl"] = normalized.imageUrl?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
        map["appHtml"] = normalized.appHtml?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
        return map
    }

    private fun normalizeMessageForCloud(msg: ChatMessage): ChatMessage {
        var imageUrl = msg.imageUrl
        var imageDropped = msg.imageDropped
        if (imageUrl != null && (imageUrl.startsWith("file://") || imageUrl.length > 900_000)) {
            imageUrl = null
            imageDropped = true
        }
        var appHtml = msg.appHtml
        var appDropped = msg.appDropped
        if (appHtml != null && appHtml.length > 400_000) {
            appHtml = null
            appDropped = true
        }
        return msg.copy(
            imageUrl = imageUrl,
            imageDropped = imageDropped,
            appHtml = appHtml,
            appDropped = appDropped
        )
    }

    private fun messageNeedsUpdate(existingDoc: DocumentSnapshot, msg: ChatMessage): Boolean {
        val current = existingDoc.toObject(
            FirestoreMessageDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: return true
        val norm = normalizeMessageForCloud(msg)
        return current.content != norm.content.take(100_000) ||
            current.imageUrl != norm.imageUrl ||
            current.appHtml != norm.appHtml ||
            current.appTruncated != norm.appTruncated ||
            current.appDropped != norm.appDropped ||
            current.imageDropped != norm.imageDropped ||
            current.failed != norm.failed ||
            current.sources != norm.sources.take(8).map { it.take(2048) }
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colRef = db.collection("users").document(uid)
            .collection("memories")
            .orderBy("clientCreatedAt", Query.Direction.DESCENDING)
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val text = doc.getString("text")?.trim()?.takeIf { it.length >= 3 } ?: return@mapNotNull null
                        val createdAt = doc.getLong("clientCreatedAt") ?: 0L
                        MemoryItem(id = doc.id, text = text, createdAt = createdAt)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        // Cloud rules for memories may not be deployed yet; keep local DataStore active.
                        emit(emptyList())
                        return@catch
                    }
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, "users/$uid/memories")
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun upsertMemories(userId: String, items: List<MemoryItem>): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        val basePath = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val colRef = db.collection("users").document(uid).collection("memories")
            val ops = items.take(50).map { item ->
                val safeId = sanitizeId(item.id)
                val payload = mapOf(
                    "userId" to uid,
                    "text" to item.text.trim().take(240),
                    "clientCreatedAt" to maxOf(0L, item.createdAt),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val docRef = colRef.document(safeId)
                val op: (com.google.firebase.firestore.WriteBatch) -> Unit = { batch ->
                    batch.set(docRef, payload)
                }
                op
            }
            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.WRITE, basePath)
            }
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val safeId = sanitizeId(memoryId)
        val path = "users/$userId/memories/$safeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            db.collection("users").document(uid).collection("memories").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.DELETE, path)
            }
            Result.failure(e)
        }
    }

    suspend fun clearMemories(userId: String): Result<Unit> {
        val basePath = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docs = db.collection("users").document(uid).collection("memories").get().await()
            val ops = docs.documents.map { doc ->
                val op: (com.google.firebase.firestore.WriteBatch) -> Unit = { batch -> batch.delete(doc.reference) }
                op
            }
            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.DELETE, basePath)
            }
            Result.failure(e)
        }
    }

    companion object {
        private val INVALID_ID_CHARS_RE = Regex("[^a-zA-Z0-9_\\-]")
    }
}
