package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.PendingImageAttachment
import com.example.data.model.QuickAction
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.PreferencesRepository
import com.example.util.AppLanguage
import com.example.util.AttachmentStorage
import com.example.util.ThemePreference
import com.example.util.stringsFor
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class NexoraViewModel(
    private val chatRepository: ChatRepository,
    private val aiRepository: GeminiAiRepository,
    private val preferencesRepository: PreferencesRepository,
    private val attachmentStorage: AttachmentStorage,
    private val currentUserId: String,
) : ViewModel() {

    private companion object {
        const val TAG = "NexoraViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingMessageText = MutableStateFlow<String?>(null)
    val streamingMessageText: StateFlow<String?> = _streamingMessageText.asStateFlow()

    private val _streamingConversationId = MutableStateFlow<String?>(null)
    val streamingConversationId: StateFlow<String?> = _streamingConversationId.asStateFlow()

    private val _aiErrorMessage = MutableStateFlow<String?>(null)
    val aiErrorMessage: StateFlow<String?> = _aiErrorMessage.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingImageAttachment?>(null)
    val pendingAttachment: StateFlow<PendingImageAttachment?> = _pendingAttachment.asStateFlow()

    private val _messageThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val messageThumbnails: StateFlow<Map<String, Bitmap>> = _messageThumbnails.asStateFlow()

    private val _lastFailedPrompt = MutableStateFlow<String?>(null)
    private var lastFailedAttachment: PendingImageAttachment? = null

    private var generationJob: Job? = null

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        chatRepository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load conversations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { conversationId ->
                if (conversationId == null) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    chatRepository.observeMessages(currentUserId, conversationId)
                        .onEach { messages ->
                            preloadThumbnails(messages)
                        }
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", rootError)
                            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Success(emptyList()),
            )

    private fun preloadThumbnails(messages: List<ChatMessage>) {
        val missingIds = messages
            .filter { it.attachmentLabel.isNotBlank() && !_messageThumbnails.value.containsKey(it.id) }
            .map { it.id }
        if (missingIds.isEmpty()) return

        viewModelScope.launch {
            val loaded = mutableMapOf<String, Bitmap>()
            for (id in missingIds) {
                attachmentStorage.loadMessageImage(id)?.let { bmp ->
                    loaded[id] = bmp
                }
            }
            if (loaded.isNotEmpty()) {
                _messageThumbnails.value = _messageThumbnails.value + loaded
            }
        }
    }

    fun onImagePicked(uri: Uri, language: AppLanguage) {
        viewModelScope.launch {
            val decoded = attachmentStorage.decodeFromUri(uri)
            if (decoded != null) {
                val (bitmap, label) = decoded
                _pendingAttachment.value = PendingImageAttachment(bitmap = bitmap, label = label)
                _aiErrorMessage.value = null
            } else {
                _aiErrorMessage.value = stringsFor(language).imageLoadError
            }
        }
    }

    fun clearPendingAttachment() {
        _pendingAttachment.value = null
    }

    fun startNewChat() {
        generationJob?.cancel()
        _isGenerating.value = false
        _streamingMessageText.value = null
        _streamingConversationId.value = null
        _aiErrorMessage.value = null
        _lastFailedPrompt.value = null
        lastFailedAttachment = null
        _pendingAttachment.value = null
        _activeConversationId.value = null
    }

    fun selectConversation(conversationId: String) {
        if (_activeConversationId.value == conversationId) return
        _aiErrorMessage.value = null
        _lastFailedPrompt.value = null
        lastFailedAttachment = null
        _activeConversationId.value = conversationId
    }

    fun dismissError() {
        _aiErrorMessage.value = null
    }

    fun triggerQuickAction(action: QuickAction, language: AppLanguage) {
        startNewChat()
        sendMessage(action.prompt, language)
    }

    fun sendStarterPrompt(prompt: String, language: AppLanguage) {
        startNewChat()
        sendMessage(prompt, language)
    }

    fun sendMessage(rawPrompt: String, language: AppLanguage) {
        val attachment = _pendingAttachment.value
        val prompt = rawPrompt.trim().ifBlank {
            if (attachment != null) stringsFor(language).defaultImagePrompt else ""
        }
        if (prompt.isEmpty() || _isGenerating.value) return

        _aiErrorMessage.value = null
        _lastFailedPrompt.value = null
        lastFailedAttachment = null
        _pendingAttachment.value = null
        generationJob?.cancel()

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingMessageText.value = null

            val existingConvId = _activeConversationId.value
            val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()

            var targetConversationId = existingConvId
            var historyForAi: List<ChatMessage> = emptyList()
            var modelOrderIndex = 1L
            var finalMessageCount = 2L
            val attachmentLabel = attachment?.label

            try {
                val userMessageId: String
                if (targetConversationId == null) {
                    val autoTitle = prompt.replace('\n', ' ').take(48).trim().ifBlank {
                        attachment?.label ?: "New Chat"
                    }
                    val createResult = chatRepository.createConversationWithFirstUserMessage(
                        userId = currentUserId,
                        title = autoTitle,
                        content = prompt,
                        language = language,
                        attachmentLabel = attachmentLabel,
                    )
                    if (createResult.isFailure) {
                        _lastFailedPrompt.value = prompt
                        lastFailedAttachment = attachment
                        _aiErrorMessage.value = createResult.exceptionOrNull()?.localizedMessage
                            ?: stringsFor(language).genericAiError
                        _isGenerating.value = false
                        return@launch
                    }
                    val (newConvId, newUserMsgId) = createResult.getOrThrow()
                    targetConversationId = newConvId
                    userMessageId = newUserMsgId
                    _activeConversationId.value = newConvId
                    historyForAi = emptyList()
                    modelOrderIndex = 1L
                    finalMessageCount = 2L
                } else {
                    val nextUserIndex = (currentMessages.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
                    val userCount = currentMessages.size.toLong() + 1L
                    val addUserResult = chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = targetConversationId,
                        role = "user",
                        content = prompt,
                        orderIndex = nextUserIndex,
                        newMessageCount = userCount,
                        language = language,
                        attachmentLabel = attachmentLabel,
                    )
                    if (addUserResult.isFailure) {
                        _lastFailedPrompt.value = prompt
                        lastFailedAttachment = attachment
                        _aiErrorMessage.value = addUserResult.exceptionOrNull()?.localizedMessage
                            ?: stringsFor(language).genericAiError
                        _isGenerating.value = false
                        return@launch
                    }
                    userMessageId = addUserResult.getOrThrow()
                    historyForAi = currentMessages
                    modelOrderIndex = nextUserIndex + 1L
                    finalMessageCount = userCount + 1L
                }

                if (attachment != null) {
                    attachmentStorage.saveMessageImage(userMessageId, attachment.bitmap)
                    _messageThumbnails.value = _messageThumbnails.value + (userMessageId to attachment.bitmap)
                }

                _streamingConversationId.value = targetConversationId

                val replyText = aiRepository.streamChatReply(
                    historyMessages = historyForAi,
                    userPrompt = prompt,
                    userImage = attachment?.bitmap,
                    language = language,
                    historyImageLookup = { msgId ->
                        _messageThumbnails.value[msgId] ?: attachmentStorage.getMemoryBitmap(msgId)
                    },
                ) { accumulated ->
                    _streamingMessageText.value = accumulated
                }

                val saveReplyResult = chatRepository.addMessageAndUpdateConversation(
                    userId = currentUserId,
                    conversationId = targetConversationId,
                    role = "model",
                    content = replyText,
                    orderIndex = modelOrderIndex,
                    newMessageCount = finalMessageCount,
                    language = language,
                )
                if (saveReplyResult.isFailure) {
                    _aiErrorMessage.value = saveReplyResult.exceptionOrNull()?.localizedMessage
                        ?: stringsFor(language).genericAiError
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _aiErrorMessage.value = stringsFor(language).timeoutError
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate Gemini response", e)
                _aiErrorMessage.value = mapFriendlyAiError(e, language)
            } finally {
                _streamingMessageText.value = null
                _streamingConversationId.value = null
                _isGenerating.value = false
            }
        }
    }

    fun regenerateLastResponse(language: AppLanguage) {
        if (_isGenerating.value) return
        val convId = _activeConversationId.value ?: return
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        if (currentMessages.isEmpty()) return

        val lastUserIndexInList = currentMessages.indexOfLast { it.role == "user" }
        if (lastUserIndexInList == -1) return

        val userMessage = currentMessages[lastUserIndexInList]
        val historyForAi = currentMessages.subList(0, lastUserIndexInList)
        val existingModelMessage = currentMessages
            .drop(lastUserIndexInList + 1)
            .lastOrNull { it.role == "model" }

        _aiErrorMessage.value = null
        generationJob?.cancel()

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingMessageText.value = null
            _streamingConversationId.value = convId

            try {
                val attachedBitmap = if (userMessage.attachmentLabel.isNotBlank()) {
                    _messageThumbnails.value[userMessage.id]
                        ?: attachmentStorage.loadMessageImage(userMessage.id)
                } else null

                val replyText = aiRepository.streamChatReply(
                    historyMessages = historyForAi,
                    userPrompt = userMessage.content,
                    userImage = attachedBitmap,
                    language = language,
                    historyImageLookup = { msgId ->
                        _messageThumbnails.value[msgId] ?: attachmentStorage.getMemoryBitmap(msgId)
                    },
                ) { accumulated ->
                    _streamingMessageText.value = accumulated
                }

                if (existingModelMessage != null) {
                    val updateResult = chatRepository.updateMessageContent(
                        userId = currentUserId,
                        conversationId = convId,
                        messageId = existingModelMessage.id,
                        newContent = replyText,
                        messageCount = currentMessages.size.toLong(),
                        language = language,
                    )
                    if (updateResult.isFailure) {
                        _aiErrorMessage.value = updateResult.exceptionOrNull()?.localizedMessage
                            ?: stringsFor(language).genericAiError
                    }
                } else {
                    val nextOrder = (currentMessages.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
                    val saveResult = chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        content = replyText,
                        orderIndex = nextOrder,
                        newMessageCount = currentMessages.size.toLong() + 1L,
                        language = language,
                    )
                    if (saveResult.isFailure) {
                        _aiErrorMessage.value = saveResult.exceptionOrNull()?.localizedMessage
                            ?: stringsFor(language).genericAiError
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Regenerate timed out", e)
                _aiErrorMessage.value = stringsFor(language).timeoutError
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to regenerate Gemini response", e)
                _aiErrorMessage.value = mapFriendlyAiError(e, language)
            } finally {
                _streamingMessageText.value = null
                _streamingConversationId.value = null
                _isGenerating.value = false
            }
        }
    }

    fun retryLastAction(language: AppLanguage) {
        val unsavedPrompt = _lastFailedPrompt.value
        if (!unsavedPrompt.isNullOrBlank() && _activeConversationId.value == null) {
            _pendingAttachment.value = lastFailedAttachment
            sendMessage(unsavedPrompt, language)
        } else {
            regenerateLastResponse(language)
        }
    }

    fun renameConversation(conversationId: String, newTitle: String, language: AppLanguage) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val result = chatRepository.renameConversation(currentUserId, conversationId, trimmed)
            if (result.isFailure) {
                _aiErrorMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: stringsFor(language).genericAiError
            }
        }
    }

    fun deleteConversation(conversationId: String, language: AppLanguage) {
        if (_activeConversationId.value == conversationId) {
            startNewChat()
        }
        viewModelScope.launch {
            val result = chatRepository.deleteConversation(currentUserId, conversationId)
            if (result.isSuccess) {
                val deletedIds = result.getOrDefault(emptyList())
                if (deletedIds.isNotEmpty()) {
                    _messageThumbnails.value = _messageThumbnails.value - deletedIds.toSet()
                    attachmentStorage.deleteMessageImages(deletedIds)
                }
            } else {
                _aiErrorMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: stringsFor(language).genericAiError
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setThemePreference(themePreference: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(themePreference)
        }
    }

    private fun mapFriendlyAiError(e: Exception, language: AppLanguage): String {
        val strings = stringsFor(language)
        return when (e) {
            is RequestTimeoutException -> strings.timeoutError
            is QuotaExceededException -> when (language) {
                AppLanguage.HINDI -> "अभी अनुरोध सीमा पूरी हो गई है। कृपया थोड़ी देर बाद पुनः प्रयास करें।"
                AppLanguage.HINGLISH -> "Abhi rate limit reach ho gayi hai. Thodi der baad retry karein."
                AppLanguage.ENGLISH -> "Rate limit reached right now. Please wait a moment and try again."
            }
            is IOException -> strings.networkError
            is ServerException -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: strings.genericAiError
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: strings.genericAiError
        }
    }
}
