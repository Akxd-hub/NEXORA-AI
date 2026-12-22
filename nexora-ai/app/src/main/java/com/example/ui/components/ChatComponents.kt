package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.PendingImageAttachment
import com.example.data.model.QuickAction
import com.example.data.model.QuickActionType
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.SuccessEmerald
import com.example.util.AppLanguage
import com.example.util.NexoraStrings
import kotlinx.coroutines.delay

@Composable
fun NexoraTopBar(
    title: String,
    language: AppLanguage,
    isDarkTheme: Boolean,
    strings: NexoraStrings,
    onToggleSidebar: () -> Unit,
    onNewChat: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val nexoraColors = LocalNexoraColors.current
    var languageMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        border = BorderStroke(0.5.dp, nexoraColors.cardBorder.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val topBarLogoSize = if (maxWidth >= 600.dp) 40.dp else 34.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onToggleSidebar,
                    modifier = Modifier.testTag("sidebar_toggle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = strings.menuContentDesc,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                NexoraOfficialLogo(
                    contentDescription = strings.appName,
                    modifier = Modifier
                        .size(topBarLogoSize)
                        .testTag("topbar_logo"),
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

            // EN / हिन्दी / Hinglish dropdown chip with 48.dp interactive height
            Box {
                Surface(
                    onClick = { languageMenuExpanded = true },
                    shape = RoundedCornerShape(20.dp),
                    color = nexoraColors.cardSurface,
                    border = BorderStroke(1.dp, nexoraColors.cardBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("language_selector_chip"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = strings.languageLabel,
                            tint = nexoraColors.accentCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = language.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                DropdownMenu(
                    expanded = languageMenuExpanded,
                    onDismissRequest = { languageMenuExpanded = false },
                ) {
                    AppLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = lang.displayLabel,
                                    fontWeight = if (lang == language) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            trailingIcon = if (lang == language) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = nexoraColors.accentCyan,
                                    )
                                }
                            } else null,
                            onClick = {
                                languageMenuExpanded = false
                                onSelectLanguage(lang)
                            },
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("theme_toggle_button"),
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = strings.toggleThemeContentDesc,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("topbar_new_chat_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = strings.newChat,
                        tint = nexoraColors.accentCyan,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NexoraHomeEmptyState(
    strings: NexoraStrings,
    onSelectQuickAction: (QuickAction) -> Unit,
    onSelectStarterPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nexoraColors = LocalNexoraColors.current
    val quickActions = remember(strings) {
        listOf(
            QuickAction(
                type = QuickActionType.STUDY_HELP,
                title = strings.studyHelpTitle,
                subtitle = strings.studyHelpSubtitle,
                prompt = strings.studyHelpPrompt,
            ),
            QuickAction(
                type = QuickActionType.CODING,
                title = strings.codingTitle,
                subtitle = strings.codingSubtitle,
                prompt = strings.codingPrompt,
            ),
            QuickAction(
                type = QuickActionType.CREATIVE_WRITING,
                title = strings.creativeTitle,
                subtitle = strings.creativeSubtitle,
                prompt = strings.creativePrompt,
            ),
            QuickAction(
                type = QuickActionType.GENERAL_KNOWLEDGE,
                title = strings.gkTitle,
                subtitle = strings.gkSubtitle,
                prompt = strings.gkPrompt,
            ),
        )
    }

    val starterChips = remember(strings) {
        listOf(
            strings.mathChipLabel to strings.mathChipPrompt,
            strings.businessChipLabel to strings.businessChipPrompt,
            strings.debugChipLabel to strings.debugChipPrompt,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val isWide = maxWidth >= 660.dp
        val homeLogoSize = when {
            maxWidth >= 900.dp -> 232.dp
            maxWidth >= 600.dp -> 198.dp
            else -> 168.dp
        }

        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexoraOfficialLogo(
                contentDescription = strings.appName,
                modifier = Modifier
                    .size(homeLogoSize)
                    .testTag("home_logo"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.greeting,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = nexoraColors.subtleText,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp),
            )

            Spacer(modifier = Modifier.height(26.dp))

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    quickActions.forEach { action ->
                        QuickActionCard(
                            action = action,
                            onClick = { onSelectQuickAction(action) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        QuickActionCard(
                            action = quickActions[0],
                            onClick = { onSelectQuickAction(quickActions[0]) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionCard(
                            action = quickActions[1],
                            onClick = { onSelectQuickAction(quickActions[1]) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        QuickActionCard(
                            action = quickActions[2],
                            onClick = { onSelectQuickAction(quickActions[2]) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionCard(
                            action = quickActions[3],
                            onClick = { onSelectQuickAction(quickActions[3]) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                starterChips.forEach { (label, prompt) ->
                    Surface(
                        onClick = { onSelectStarterPrompt(prompt) },
                        shape = RoundedCornerShape(24.dp),
                        color = nexoraColors.cardSurface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, nexoraColors.cardBorder),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = nexoraColors.accentCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    action: QuickAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nexoraColors = LocalNexoraColors.current
    val (icon: ImageVector, accentColor: Color) = when (action.type) {
        QuickActionType.STUDY_HELP -> Icons.Rounded.AutoStories to Color(0xFF38BDF8)
        QuickActionType.CODING -> Icons.Rounded.Code to Color(0xFF818CF8)
        QuickActionType.CREATIVE_WRITING -> Icons.Rounded.EditNote to Color(0xFFC084FC)
        QuickActionType.GENERAL_KNOWLEDGE -> Icons.Rounded.Public to Color(0xFF34D399)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = nexoraColors.cardSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, nexoraColors.cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("quick_action_${action.type.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = action.title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = action.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = nexoraColors.subtleText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    attachedBitmap: Bitmap?,
    isLatestModelMessage: Boolean,
    isGenerating: Boolean,
    strings: NexoraStrings,
    onRegenerate: () -> Unit,
) {
    val nexoraColors = LocalNexoraColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    if (message.role == "user") {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp,
                ),
                color = Color.Transparent,
                modifier = Modifier.widthIn(max = 560.dp),
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            brush = nexoraColors.userBubbleGradient,
                            shape = RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 6.dp,
                                bottomStart = 20.dp,
                                bottomEnd = 20.dp,
                            ),
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (attachedBitmap != null) {
                        Image(
                            bitmap = attachedBitmap.asImageBitmap(),
                            contentDescription = message.attachmentLabel.ifBlank { strings.imageAttachedLabel },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else if (message.attachmentLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = message.attachmentLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                }
            }
        }
    } else {
        AssistantMessageBlock(
            content = message.content,
            isStreaming = false,
            showRegenerate = isLatestModelMessage && !isGenerating,
            copied = copied,
            strings = strings,
            onCopy = {
                clipboard.setText(AnnotatedString(message.content))
                copied = true
            },
            onRegenerate = onRegenerate,
        )
    }
}

@Composable
fun StreamingAssistantBubble(
    text: String,
    strings: NexoraStrings,
) {
    AssistantMessageBlock(
        content = text,
        isStreaming = true,
        showRegenerate = false,
        copied = false,
        strings = strings,
        onCopy = {},
        onRegenerate = {},
    )
}

@Composable
private fun AssistantMessageBlock(
    content: String,
    isStreaming: Boolean,
    showRegenerate: Boolean,
    copied: Boolean,
    strings: NexoraStrings,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
) {
    val nexoraColors = LocalNexoraColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            NexoraOfficialLogo(
                contentDescription = strings.assistantLabel,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.assistantLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    brush = nexoraColors.brandGradient
                ),
            )
            if (isStreaming) {
                Spacer(modifier = Modifier.width(8.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = nexoraColors.accentCyan,
                    strokeWidth = 2.dp,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = nexoraColors.cardSurface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, nexoraColors.cardBorder.copy(alpha = 0.8f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                MarkdownRenderer(
                    markdown = if (isStreaming) "$content ▍" else content,
                    copyCodeLabel = strings.copyCode,
                    copiedLabel = strings.copied,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!isStreaming) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onCopy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("copy_message_button"),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = strings.copyMessage,
                        tint = if (copied) SuccessEmerald else nexoraColors.subtleText,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (copied) strings.copied else strings.copyMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) SuccessEmerald else nexoraColors.subtleText,
                    )
                }

                if (showRegenerate) {
                    TextButton(
                        onClick = onRegenerate,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("regenerate_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.regenerate,
                            tint = nexoraColors.accentCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.regenerate,
                            style = MaterialTheme.typography.labelMedium,
                            color = nexoraColors.accentCyan,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NexoraThinkingIndicator(strings: NexoraStrings) {
    val nexoraColors = LocalNexoraColors.current
    val transition = rememberInfiniteTransition(label = "thinking_dots")

    val alpha1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot1",
    )
    val alpha2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 180, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot2",
    )
    val alpha3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot3",
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = nexoraColors.cardSurface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, nexoraColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexoraOfficialLogo(
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThinkingOrb(color = nexoraColors.accentCyan, alpha = alpha1)
                ThinkingOrb(color = MaterialTheme.colorScheme.primary, alpha = alpha2)
                ThinkingOrb(color = nexoraColors.accentPurple, alpha = alpha3)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = strings.thinkingLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = nexoraColors.subtleText,
            )
        }
    }
}

@Composable
private fun ThinkingOrb(color: Color, alpha: Float) {
    Box(
        modifier = Modifier
            .size(9.dp)
            .scale(0.8f + alpha * 0.3f)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
fun ChatInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    pendingAttachment: PendingImageAttachment?,
    isGenerating: Boolean,
    strings: NexoraStrings,
    onPickImage: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nexoraColors = LocalNexoraColors.current
    val canSend = (value.isNotBlank() || pendingAttachment != null) && !isGenerating

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pendingAttachment != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = nexoraColors.cardSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, nexoraColors.accentCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        bitmap = pendingAttachment.bitmap.asImageBitmap(),
                        contentDescription = pendingAttachment.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.imageAttachedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = nexoraColors.accentCyan,
                        )
                        Text(
                            text = pendingAttachment.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onRemoveAttachment,
                        modifier = Modifier.testTag("remove_image_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.removeImageDesc,
                            tint = nexoraColors.subtleText,
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = nexoraColors.inputSurface.copy(alpha = 0.94f),
            border = BorderStroke(
                width = 1.2.dp,
                brush = if (value.isNotBlank() || pendingAttachment != null) nexoraColors.brandGradient
                else Brush.linearGradient(listOf(nexoraColors.cardBorder, nexoraColors.cardBorder)),
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                IconButton(
                    onClick = onPickImage,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .testTag("attach_image_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = strings.attachImageDesc,
                        tint = nexoraColors.accentCyan,
                        modifier = Modifier.size(22.dp),
                    )
                }

                TextField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = {
                        Text(
                            text = strings.inputPlaceholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = nexoraColors.subtleText,
                        )
                    },
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend) onSend() }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onBackground,
                        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                )

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .testTag("send_message_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                brush = if (canSend) {
                                    Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF9333EA)))
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            nexoraColors.cardBorder,
                                            nexoraColors.cardBorder,
                                        )
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = strings.sendContentDesc,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
