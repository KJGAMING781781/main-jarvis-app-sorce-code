package com.example.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ActionStatus
import com.example.model.CommandCategory
import com.example.model.ConversationTurn
import com.example.model.NoteItem
import com.example.ui.components.HologramWatermarkBackground
import com.example.ui.components.HudGlassPanel
import com.example.ui.components.HudPillButton
import com.example.ui.components.JarvisAvatarBadge
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    uiState: JarvisUiState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (CommandCategory) -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onRerunCommand: (String) -> Unit,
    onDeleteTurn: (String) -> Unit,
    onClearAll: () -> Unit,
    onToggleNote: (String, Boolean) -> Unit,
    onDeleteNote: (String) -> Unit,
    onShowBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current

    val filteredHistory = remember(uiState.historyTurns, uiState.historyQuery, uiState.selectedHistoryCategory) {
        uiState.historyTurns.filter { turn ->
            val matchesCat = uiState.selectedHistoryCategory == CommandCategory.ALL ||
                turn.category == uiState.selectedHistoryCategory
            val q = uiState.historyQuery.trim()
            val matchesQuery = q.isEmpty() ||
                turn.userText.contains(q, ignoreCase = true) ||
                turn.jarvisReply.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        HologramWatermarkBackground(enabled = uiState.settings.hologramEnabled)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CONVERSATION & TASK LOGS",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    if (uiState.historyTurns.isNotEmpty() || uiState.notes.isNotEmpty()) {
                        HudPillButton(
                            text = "Clear All",
                            isDanger = true,
                            testTag = "clear_history_button",
                            onClick = onClearAll
                        )
                    }
                }

                // Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.subCardFill)
                        .border(1.dp, palette.accentSecondary.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (uiState.historyQuery.isEmpty()) {
                            Text(
                                text = "Search voice & AI conversations…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.historyQuery,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accentPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_search_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommandCategory.entries.forEach { cat ->
                        val selected = cat == uiState.selectedHistoryCategory
                        val label = when (cat) {
                            CommandCategory.ALL -> "All"
                            CommandCategory.VOICE -> "Voice"
                            CommandCategory.AI_CHAT -> "AI Chat"
                            CommandCategory.AUTOMATION -> "Automation"
                        }
                        Surface(
                            onClick = { onSelectCategory(cat) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                            border = BorderStroke(1.2.dp, if (selected) palette.accentPrimary else palette.divider),
                            modifier = Modifier
                                .testTag("history_filter_${cat.name.lowercase()}")
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) palette.accentPrimary else palette.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            if (filteredHistory.isEmpty() && uiState.notes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    HudGlassPanel(modifier = Modifier.widthIn(max = 420.dp), showTechTicks = true) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(44.dp))
                            Text("No Logs Recorded", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                            Text(
                                text = "Use voice commands or AI Chat to start building your encrypted Room history, Sir.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.notes.isNotEmpty()) {
                        item(key = "notes_panel") {
                            NotesHudCard(
                                notes = uiState.notes,
                                onToggle = onToggleNote,
                                onDelete = onDeleteNote
                            )
                        }
                    }

                    items(filteredHistory, key = { it.id }) { turn ->
                        HistoryTurnCard(
                            turn = turn,
                            onReplay = { onReplayTurn(turn) },
                            onRerun = { onRerunCommand(turn.userText) },
                            onCopy = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("JARVIS Log", turn.jarvisReply))
                                onShowBanner("Copied to clipboard")
                            },
                            onDelete = { onDeleteTurn(turn.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesHudCard(
    notes: List<NoteItem>,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    HudGlassPanel(showTechTicks = true) {
        Text("SAVED NOTES & REMINDERS", style = MaterialTheme.typography.titleMedium, color = palette.accentPrimary)
        Spacer(modifier = Modifier.height(8.dp))
        notes.forEachIndexed { idx, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(item.id, item.isCompleted) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (item.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = "Toggle note",
                    tint = if (item.isCompleted) palette.success else palette.accentPrimary
                )
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.isCompleted) palette.textMuted else palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onDelete(item.id) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete note", tint = palette.danger)
                }
            }
            if (idx < notes.lastIndex) HorizontalDivider(color = palette.divider)
        }
    }
}

@Composable
private fun HistoryTurnCard(
    turn: ConversationTurn,
    onReplay: () -> Unit,
    onRerun: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val timeFormatted = remember(turn.timestampMillis) {
        SimpleDateFormat("h:mm a • MMM d", Locale.getDefault()).format(Date(turn.timestampMillis))
    }

    HudGlassPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${turn.language.code} • ${turn.personalityMode.badge}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accentPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accentPrimary.copy(alpha = 0.14f))
                        .border(1.dp, palette.accentPrimary.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
                Text(timeFormatted, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onReplay) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = "Speak", tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRerun) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Re-run", tint = palette.accentSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = palette.danger, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UserAvatarBadge(size = 30.dp)
            Text(
                text = turn.userText,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JarvisAvatarBadge(size = 30.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = turn.jarvisReply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                turn.pendingAction?.let { action ->
                    Spacer(modifier = Modifier.height(4.dp))
                    val statusColor = when (turn.actionStatus) {
                        ActionStatus.EXECUTED -> palette.success
                        ActionStatus.CANCELLED -> palette.danger
                        ActionStatus.PENDING -> palette.accentPrimary
                    }
                    Text(
                        text = "${action.title} • ${turn.actionStatus.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }
        }
    }
}
