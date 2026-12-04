package com.example.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.ActionStatus
import com.example.model.AssistantLanguage
import com.example.model.AssistantState
import com.example.model.CommandCategory
import com.example.model.ConversationTurn
import com.example.ui.components.HologramWatermarkBackground
import com.example.ui.components.HudGlassPanel
import com.example.ui.components.HudPillButton
import com.example.ui.components.JarvisAvatarBadge
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AiChatScreen(
    uiState: JarvisUiState,
    onInputChange: (String) -> Unit,
    onSendPrompt: () -> Unit,
    onAttachImage: (Uri?) -> Unit,
    onToggleVoice: () -> Unit,
    onStopGeneration: () -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onRegenerateTurn: (ConversationTurn) -> Unit,
    onRunAction: (ConversationTurn) -> Unit,
    onCancelAction: (ConversationTurn) -> Unit,
    onClearChat: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onShowBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val hasAnyApiKey = uiState.hasApiKey || uiState.hasGroqApiKey
    val activeModelLabel = when {
        uiState.settings.aiProvider == com.example.model.AiProvider.GROQ || (!uiState.hasApiKey && uiState.hasGroqApiKey) ->
            uiState.settings.resolvedGroqModelId ?: uiState.settings.groqModel.displayName
        else ->
            uiState.settings.resolvedGeminiModelId ?: uiState.settings.geminiModel.displayName
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) onToggleVoice() else onShowBanner("Microphone permission required for voice input.")
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAttachImage(uri)
    }

    Box(modifier = modifier.fillMaxSize()) {
        HologramWatermarkBackground(enabled = uiState.settings.hologramEnabled)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = activeModelLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .testTag("chat_api_key_pill")
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (hasAnyApiKey) palette.success.copy(alpha = 0.14f) else palette.warning.copy(alpha = 0.18f)
                            )
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (hasAnyApiKey) "• API READY" else "• Add API Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasAnyApiKey) palette.success else palette.warning
                        )
                    }
                }

                if (uiState.chatTurns.isNotEmpty()) {
                    IconButton(onClick = onClearChat) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear conversation",
                            tint = palette.danger
                        )
                    }
                }
            }

            // Messages List
            if (uiState.chatTurns.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    HudGlassPanel(
                        modifier = Modifier.widthIn(max = 460.dp),
                        showTechTicks = true
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            JarvisAvatarBadge(size = 48.dp)
                            Text(
                                text = "JARVIS AI Intelligence",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Ask anything, attach an image for Gemini Vision, or issue Android device automation commands in natural language.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                            if (!hasAnyApiKey) {
                                Spacer(modifier = Modifier.height(4.dp))
                                HudPillButton(
                                    text = "Add API Key in Settings",
                                    testTag = "chat_open_settings_btn",
                                    onClick = onOpenSettings
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    reverseLayout = true,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.chatTurns, key = { it.id }) { turn ->
                        ChatTurnBubble(
                            turn = turn,
                            onCopy = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("JARVIS Reply", turn.jarvisReply))
                                onShowBanner("Response copied to clipboard")
                            },
                            onSpeak = { onReplayTurn(turn) },
                            onRegenerate = { onRegenerateTurn(turn) },
                            onRunAction = { onRunAction(turn) },
                            onCancelAction = { onCancelAction(turn) }
                        )
                    }
                }
            }

            // Attached Image Thumbnail Preview
            uiState.attachedImageUri?.let { uri ->
                AttachedImagePreviewChip(
                    uri = uri,
                    onRemove = { onAttachImage(null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(bottom = 6.dp)
                )
            }

            // Chat Input Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(palette.panelFillTop, palette.panelFillBottom)))
                    .border(1.3.dp, palette.accentPrimary.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("chat_attach_image")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = "Attach image", tint = palette.accentPrimary)
                }

                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) onToggleVoice() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (uiState.assistantState == AssistantState.LISTENING) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = "Voice input",
                        tint = if (uiState.assistantState == AssistantState.LISTENING) palette.danger else palette.accentPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (uiState.commandInput.isEmpty()) {
                        Text(
                            text = if (uiState.settings.language == AssistantLanguage.HINDI) {
                                stringResource(R.string.input_placeholder_hi)
                            } else {
                                stringResource(R.string.input_placeholder)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = uiState.commandInput,
                        onValueChange = onInputChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accentPrimary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSendPrompt() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field")
                    )
                }

                val isGenerating = uiState.assistantState == AssistantState.THINKING ||
                    uiState.chatTurns.firstOrNull()?.isStreaming == true

                Surface(
                    onClick = { if (isGenerating) onStopGeneration() else onSendPrompt() },
                    shape = CircleShape,
                    color = if (isGenerating) palette.dangerFill else palette.accentPrimary.copy(alpha = 0.25f),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("chat_send_or_stop")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isGenerating) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isGenerating) "Stop generation" else "Send",
                            tint = if (isGenerating) palette.danger else palette.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTurnBubble(
    turn: ConversationTurn,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: () -> Unit,
    onRunAction: () -> Unit,
    onCancelAction: () -> Unit
) {
    val palette = LocalJarvisPalette.current

    HudGlassPanel(cornerRadius = 18.dp) {
        // User Query
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UserAvatarBadge(size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (turn.hasAttachedImage) "Sir • [Image Attached]" else "Sir",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = turn.userText,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))

        // JARVIS Reply
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JarvisAvatarBadge(size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "JARVIS • ${turn.personalityMode.badge}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accentPrimary
                    )
                    if (turn.isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = palette.accentPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                MarkdownFormattedReply(text = turn.jarvisReply.ifBlank { "Analyzing, Sir…" })
            }
        }

        // Action Sub-Card
        turn.pendingAction?.let { action ->
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.subCardFill)
                    .border(1.dp, palette.accentSecondary.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(action.title, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Text(action.subtitle, style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                }
                if (turn.actionStatus == ActionStatus.PENDING) {
                    HudPillButton(text = "Run", testTag = "chat_run_${turn.id}", onClick = onRunAction)
                    HudPillButton(text = "Cancel", isDanger = true, testTag = "chat_cancel_${turn.id}", onClick = onCancelAction)
                } else {
                    Text(
                        text = turn.actionStatus.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (turn.actionStatus == ActionStatus.EXECUTED) palette.success else palette.danger
                    )
                }
            }
        }

        // Footer Controls: Copy, Speak, Regenerate
        if (!turn.isStreaming) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy response", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onSpeak) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = "Speak response", tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRegenerate) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Regenerate response", tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MarkdownFormattedReply(text: String) {
    val palette = LocalJarvisPalette.current
    val segments = text.split("```")

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        segments.forEachIndexed { idx, segment ->
            if (idx % 2 == 1) {
                // Fenced code block
                val codeLines = segment.lines()
                val codeBody = if (codeLines.size > 1 && codeLines.first().length <= 14 && !codeLines.first().contains(" ")) {
                    codeLines.drop(1).joinToString("\n")
                } else segment
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF020814))
                        .border(1.dp, palette.accentSecondary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = codeBody.trim(),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp
                        ),
                        color = palette.accentPrimary
                    )
                }
            } else if (segment.isNotBlank()) {
                val styled = buildAnnotatedString {
                    val parts = segment.trim().split("**")
                    parts.forEachIndexed { pIdx, part ->
                        if (pIdx % 2 == 1) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = palette.textPrimary)) {
                                append(part)
                            }
                        } else {
                            append(part)
                        }
                    }
                }
                Text(
                    text = styled,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun AttachedImagePreviewChip(
    uri: Uri,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val bmp by produceState<ImageBitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.subCardFill)
            .border(1.dp, palette.accentPrimary, RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        bmp?.let {
            Image(
                bitmap = it,
                contentDescription = "Attached image",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        }
        Text(
            text = "Image attached for Gemini Vision",
            style = MaterialTheme.typography.labelLarge,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, contentDescription = "Remove image", tint = palette.danger)
        }
    }
}
