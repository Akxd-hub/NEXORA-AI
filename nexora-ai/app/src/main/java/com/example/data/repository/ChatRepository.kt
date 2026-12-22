package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.util.AppLanguage
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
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

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("conversations")
                .document(conversationId)
                .collection("messages")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversationWithFirstUserMessage(
        userId: String,
        title: String,
        content: String,
        language: AppLanguage,
        attachmentLabel: String? = null,
    ): Result<Pair<String, String>> {
        var targetPath = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val sanitizedTitle = title.trim().take(120).ifBlank { "New Chat" }
            val sanitizedContent = content.trim().take(32000)
            require(sanitizedContent.isNotEmpty()) { "Message content cannot be empty." }
            val preview = sanitizedContent.replace('\n', ' ').take(280)
            val sanitizedAttachment = attachmentLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document()
            val msgRef = convRef.collection("messages").document()
            targetPath = convRef.path

            val convPayload = mapOf(
                "userId" to uid,
                "title" to sanitizedTitle,
                "language" to language.code,
                "lastMessagePreview" to preview,
                "messageCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val msgPayload = mapOf(
                "userId" to uid,
                "conversationId" to convRef.id,
                "role" to "user",
                "content" to sanitizedContent,
                "language" to language.code,
                "attachmentLabel" to sanitizedAttachment,
                "orderIndex" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(convRef, convPayload)
            batch.set(msgRef, msgPayload)
            batch.commit().await()

            Result.success(convRef.id to msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, targetPath)
            Result.failure(e)
        }
    }

    suspend fun addMessageAndUpdateConversation(
        userId: String,
        conversationId: String,
        role: String,
        content: String,
        orderIndex: Long,
        newMessageCount: Long,
        language: AppLanguage,
        attachmentLabel: String? = null,
    ): Result<String> {
        var targetPath = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank." }
            require(role == "user" || role == "model") { "Invalid message role." }

            val sanitizedContent = content.trim().take(32000)
            require(sanitizedContent.isNotEmpty()) { "Message content cannot be empty." }
            val preview = sanitizedContent.replace('\n', ' ').take(280)
            val sanitizedAttachment = attachmentLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            targetPath = msgRef.path

            val msgPayload = mapOf(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to role,
                "content" to sanitizedContent,
                "language" to language.code,
                "attachmentLabel" to sanitizedAttachment,
                "orderIndex" to orderIndex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val convUpdate = mapOf(
                "lastMessagePreview" to preview,
                "messageCount" to newMessageCount,
                "language" to language.code,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(convRef, convUpdate)
            batch.commit().await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, targetPath)
            Result.failure(e)
        }
    }

    suspend fun updateMessageContent(
        userId: String,
        conversationId: String,
        messageId: String,
        newContent: String,
        messageCount: Long,
        language: AppLanguage,
    ): Result<Unit> {
        var targetPath = "users/$userId/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(conversationId.isNotBlank() && messageId.isNotBlank()) { "IDs must not be blank." }

            val sanitizedContent = newContent.trim().take(32000)
            require(sanitizedContent.isNotEmpty()) { "Message content cannot be empty." }
            val preview = sanitizedContent.replace('\n', ' ').take(280)

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document(messageId)
            targetPath = msgRef.path

            val batch = db.batch()
            batch.update(
                msgRef,
                mapOf(
                    "content" to sanitizedContent,
                    "language" to language.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessagePreview" to preview,
                    "messageCount" to messageCount,
                    "language" to language.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, targetPath)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String,
    ): Result<Unit> {
        var targetPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank." }

            val sanitizedTitle = newTitle.trim().take(120)
            require(sanitizedTitle.isNotEmpty()) { "Title cannot be empty." }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            targetPath = convRef.path

            convRef.update(
                mapOf(
                    "title" to sanitizedTitle,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, targetPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(
        userId: String,
        conversationId: String,
    ): Result<List<String>> {
        var targetPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank." }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            targetPath = convRef.path

            val messagesSnap = convRef.collection("messages").get().await()
            val messageDocs = messagesSnap.documents
            val deletedMessageIds = messageDocs.map { it.id }

            val chunks = messageDocs.chunked(400)
            if (chunks.isEmpty()) {
                convRef.delete().await()
            } else {
                chunks.forEachIndexed { index, chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.delete(doc.reference) }
                    if (index == chunks.lastIndex) {
                        batch.delete(convRef)
                    }
                    batch.commit().await()
                }
            }

            Result.success(deletedMessageIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, targetPath)
            Result.failure(e)
        }
    }
}
