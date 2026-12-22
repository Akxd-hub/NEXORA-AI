package com.example

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.ChatMessage
import com.example.data.model.PendingImageAttachment
import com.example.data.model.QuickAction
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.UserPreferences
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.ChatInputBar
import com.example.ui.components.MessageBubble
import com.example.ui.components.NexoraHomeEmptyState
import com.example.ui.components.NexoraOfficialLogo
import com.example.ui.components.NexoraSidebar
import com.example.ui.components.NexoraThinkingIndicator
import com.example.ui.components.NexoraTopBar
import com.example.ui.components.StreamingAssistantBubble
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.NexoraTheme
import com.example.ui.viewmodel.NexoraViewModel
import com.example.util.AppLanguage
import com.example.util.AttachmentStorage
import com.example.util.NexoraStrings
import com.example.util.ThemePreference
import com.example.util.configureAppCheck
import com.example.util.stringsFor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            NexoraRoot()
        }
    }
}

@Composable
private fun NexoraRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepo = remember(context) { PreferencesRepository(context) }
    val userPrefs by preferencesRepo.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences()
    )

    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (userPrefs.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> systemDark
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    NexoraTheme(darkTheme = useDarkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                language = userPrefs.language,
                onLanguageChange = { lang ->
                    scope.launch { preferencesRepo.setLanguage(lang) }
                },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                },
            )
        } else {
            val uid = user.uid
            key(uid) {
                NexoraAuthenticatedShell(
                    currentUserId = uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email.orEmpty(),
                    userPrefs = userPrefs,
                    isDarkTheme = useDarkTheme,
                    preferencesRepository = preferencesRepo,
                )
            }
        }
    }
}

@Composable
private fun NexoraAuthenticatedShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    userPrefs: UserPreferences,
    isDarkTheme: Boolean,
    preferencesRepository: PreferencesRepository,
) {
    val viewModel: NexoraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NexoraViewModel(
                    chatRepository = ChatRepository(db),
                    aiRepository = GeminiAiRepository(),
                    preferencesRepository = preferencesRepository,
                    attachmentStorage = AttachmentStorage(app),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingMessageText.collectAsStateWithLifecycle()
    val streamingConvId by viewModel.streamingConversationId.collectAsStateWithLifecycle()
    val aiErrorMessage by viewModel.aiErrorMessage.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val messageThumbnails by viewModel.messageThumbnails.collectAsStateWithLifecycle()

    val strings = stringsFor(userPrefs.language)
    var inputText by rememberSaveable { mutableStateOf("") }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.onImagePicked(uri, userPrefs.language)
            }
        },
    )

    val activeTitle = remember(conversationsState, activeConversationId, strings) {
        val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
        conversations.firstOrNull { it.id == activeConversationId }?.title ?: strings.appName
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var desktopSidebarExpanded by rememberSaveable { mutableStateOf(true) }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && activeConversationId != null) {
        viewModel.startNewChat()
    }

    val signOutAction: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    val toggleThemeAction: () -> Unit = {
        val next = if (isDarkTheme) ThemePreference.LIGHT else ThemePreference.DARK
        viewModel.setThemePreference(next)
    }

    val pickImageAction: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = desktopSidebarExpanded) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        NexoraSidebar(
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            language = userPrefs.language,
                            themePreference = userPrefs.themePreference,
                            strings = strings,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onNewChat = { viewModel.startNewChat() },
                            onSelectConversation = { id -> viewModel.selectConversation(id) },
                            onRenameConversation = { id, title ->
                                viewModel.renameConversation(id, title, userPrefs.language)
                            },
                            onDeleteConversation = { id ->
                                viewModel.deleteConversation(id, userPrefs.language)
                            },
                            onLanguageChange = { viewModel.setLanguage(it) },
                            onThemeChange = { viewModel.setThemePreference(it) },
                            onSignOut = signOutAction,
                            modifier = Modifier.width(300.dp),
                        )
                        VerticalDivider(color = LocalNexoraColors.current.cardBorder)
                    }
                }

                NexoraMainChatPane(
                    title = activeTitle,
                    activeConversationId = activeConversationId,
                    messagesState = messagesState,
                    messageThumbnails = messageThumbnails,
                    pendingAttachment = pendingAttachment,
                    isGenerating = isGenerating,
                    streamingText = if (streamingConvId == activeConversationId) streamingText else null,
                    aiErrorMessage = aiErrorMessage,
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    language = userPrefs.language,
                    isDarkTheme = isDarkTheme,
                    strings = strings,
                    onToggleSidebar = { desktopSidebarExpanded = !desktopSidebarExpanded },
                    onNewChat = { viewModel.startNewChat() },
                    onSelectLanguage = { viewModel.setLanguage(it) },
                    onToggleTheme = toggleThemeAction,
                    onSelectQuickAction = { action ->
                        viewModel.triggerQuickAction(action, userPrefs.language)
                    },
                    onSelectStarterPrompt = { prompt ->
                        viewModel.sendStarterPrompt(prompt, userPrefs.language)
                    },
                    onPickImage = pickImageAction,
                    onRemoveAttachment = { viewModel.clearPendingAttachment() },
                    onSend = {
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendMessage(toSend, userPrefs.language)
                    },
                    onRegenerate = { viewModel.regenerateLastResponse(userPrefs.language) },
                    onRetryError = { viewModel.retryLastAction(userPrefs.language) },
                    onDismissError = { viewModel.dismissError() },
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = Color.Transparent,
                        modifier = Modifier.widthIn(max = 310.dp),
                    ) {
                        NexoraSidebar(
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            language = userPrefs.language,
                            themePreference = userPrefs.themePreference,
                            strings = strings,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onNewChat = {
                                viewModel.startNewChat()
                                scope.launch { drawerState.close() }
                            },
                            onSelectConversation = { id ->
                                viewModel.selectConversation(id)
                                scope.launch { drawerState.close() }
                            },
                            onRenameConversation = { id, title ->
                                viewModel.renameConversation(id, title, userPrefs.language)
                            },
                            onDeleteConversation = { id ->
                                viewModel.deleteConversation(id, userPrefs.language)
                            },
                            onLanguageChange = { viewModel.setLanguage(it) },
                            onThemeChange = { viewModel.setThemePreference(it) },
                            onSignOut = signOutAction,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
            ) {
                NexoraMainChatPane(
                    title = activeTitle,
                    activeConversationId = activeConversationId,
                    messagesState = messagesState,
                    messageThumbnails = messageThumbnails,
                    pendingAttachment = pendingAttachment,
                    isGenerating = isGenerating,
                    streamingText = if (streamingConvId == activeConversationId) streamingText else null,
                    aiErrorMessage = aiErrorMessage,
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    language = userPrefs.language,
                    isDarkTheme = isDarkTheme,
                    strings = strings,
                    onToggleSidebar = {
                        scope.launch {
                            if (drawerState.isOpen) drawerState.close() else drawerState.open()
                        }
                    },
                    onNewChat = { viewModel.startNewChat() },
                    onSelectLanguage = { viewModel.setLanguage(it) },
                    onToggleTheme = toggleThemeAction,
                    onSelectQuickAction = { action ->
                        viewModel.triggerQuickAction(action, userPrefs.language)
                    },
                    onSelectStarterPrompt = { prompt ->
                        viewModel.sendStarterPrompt(prompt, userPrefs.language)
                    },
                    onPickImage = pickImageAction,
                    onRemoveAttachment = { viewModel.clearPendingAttachment() },
                    onSend = {
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendMessage(toSend, userPrefs.language)
                    },
                    onRegenerate = { viewModel.regenerateLastResponse(userPrefs.language) },
                    onRetryError = { viewModel.retryLastAction(userPrefs.language) },
                    onDismissError = { viewModel.dismissError() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun NexoraMainChatPane(
    title: String,
    activeConversationId: String?,
    messagesState: UiState<List<ChatMessage>>,
    messageThumbnails: Map<String, Bitmap>,
    pendingAttachment: PendingImageAttachment?,
    isGenerating: Boolean,
    streamingText: String?,
    aiErrorMessage: String?,
    inputText: String,
    onInputChange: (String) -> Unit,
    language: AppLanguage,
    isDarkTheme: Boolean,
    strings: NexoraStrings,
    onToggleSidebar: () -> Unit,
    onNewChat: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectQuickAction: (QuickAction) -> Unit,
    onSelectStarterPrompt: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onSend: () -> Unit,
    onRegenerate: () -> Unit,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nexoraColors = LocalNexoraColors.current
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val latestModelMsgId = remember(messages) {
        messages.lastOrNull { it.role == "model" }?.id
    }

    LaunchedEffect(messages.size, streamingText?.length, isGenerating) {
        val totalItems = messages.size + (if (isGenerating) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(nexoraColors.backgroundGradient),
    ) {
        NexoraTopBar(
            title = title,
            language = language,
            isDarkTheme = isDarkTheme,
            strings = strings,
            onToggleSidebar = onToggleSidebar,
            onNewChat = onNewChat,
            onSelectLanguage = onSelectLanguage,
            onToggleTheme = onToggleTheme,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                activeConversationId == null && !isGenerating -> {
                    NexoraHomeEmptyState(
                        strings = strings,
                        onSelectQuickAction = onSelectQuickAction,
                        onSelectStarterPrompt = onSelectStarterPrompt,
                    )
                }

                messagesState is UiState.Loading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        NexoraOfficialLogo(
                            contentDescription = strings.appName,
                            modifier = Modifier.size(112.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        CircularProgressIndicator(color = nexoraColors.accentCyan)
                    }
                }

                messagesState is UiState.Error -> {
                    Text(
                        text = messagesState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(24.dp),
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .widthIn(max = 860.dp)
                            .fillMaxSize(),
                    ) {
                        itemsIndexed(messages, key = { _, msg -> msg.id }) { _, message ->
                            MessageBubble(
                                message = message,
                                attachedBitmap = messageThumbnails[message.id],
                                isLatestModelMessage = message.id == latestModelMsgId,
                                isGenerating = isGenerating,
                                strings = strings,
                                onRegenerate = onRegenerate,
                            )
                        }

                        if (isGenerating) {
                            item(key = "streaming_or_thinking") {
                                if (!streamingText.isNullOrEmpty()) {
                                    StreamingAssistantBubble(
                                        text = streamingText,
                                        strings = strings,
                                    )
                                } else {
                                    NexoraThinkingIndicator(strings = strings)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!aiErrorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = aiErrorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetryError) {
                        Text(strings.retry)
                    }
                    TextButton(onClick = onDismissError) {
                        Text(strings.dismiss)
                    }
                }
            }
        }

        ChatInputBar(
            value = inputText,
            onValueChange = onInputChange,
            pendingAttachment = pendingAttachment,
            isGenerating = isGenerating,
            strings = strings,
            onPickImage = onPickImage,
            onRemoveAttachment = onRemoveAttachment,
            onSend = onSend,
        )
    }
}
