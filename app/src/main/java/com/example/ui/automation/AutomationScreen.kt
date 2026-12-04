package com.example.ui.automation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoNotDisturb
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.JarvisAction
import com.example.ui.components.HologramWatermarkBackground
import com.example.ui.components.HudGlassPanel
import com.example.ui.components.HudPillButton
import com.example.ui.components.HudToggleSwitch
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    uiState: JarvisUiState,
    onRunAction: (JarvisAction) -> Unit,
    onSetAutomationEnabled: (Boolean) -> Unit,
    onSetConfirmSensitive: (Boolean) -> Unit,
    onAddCustomCommand: (phrase: String, type: String, payload: String) -> Unit,
    onDeleteCustomCommand: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    var showAddDialog by remember { mutableStateOf(false) }
    var newPhrase by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("OPEN_APP") }
    var newPayload by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize()) {
        HologramWatermarkBackground(enabled = uiState.settings.hologramEnabled)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Master Automation Controls
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("AUTOMATION ENGINE", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Device Automation", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text("Allow voice & Gemini to dispatch Android intents", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    HudToggleSwitch(
                        checked = uiState.settings.automationEnabled,
                        onCheckedChange = onSetAutomationEnabled,
                        testTag = "auto_master_switch"
                    )
                }

                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Confirm Sensitive Actions", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text("Require explicit Sir confirmation for Calls, SMS, WhatsApp & DND", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    HudToggleSwitch(
                        checked = uiState.settings.confirmSensitiveActions,
                        onCheckedChange = onSetConfirmSensitive,
                        testTag = "auto_confirm_switch"
                    )
                }
            }

            // 2. Application Launcher
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("APPLICATION LAUNCHER", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.quickLaunchApps.forEach { target ->
                        Surface(
                            onClick = { onRunAction(JarvisAction.OpenApp(target.displayName, target.packageHint)) },
                            enabled = target.isAvailable,
                            shape = RoundedCornerShape(12.dp),
                            color = palette.subCardFill,
                            border = BorderStroke(
                                1.dp,
                                if (target.isAvailable) palette.accentPrimary.copy(alpha = 0.7f) else palette.divider
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Apps,
                                    contentDescription = target.displayName,
                                    tint = if (target.isAvailable) palette.accentPrimary else palette.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = target.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (target.isAvailable) palette.textPrimary else palette.textMuted
                                    )
                                    Text(
                                        text = if (target.isAvailable) "Available" else "Not Installed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (target.isAvailable) palette.success else palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Device Hardware & System Controls
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("DEVICE CONTROLS", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(10.dp))

                // Media Volume Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = "Media Volume", tint = palette.accentPrimary)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Media Volume", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("${uiState.mediaVolumePercent}%", style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
                        }
                        Slider(
                            value = uiState.mediaVolumePercent.toFloat(),
                            onValueChange = { pct ->
                                onRunAction(JarvisAction.MediaVolume("SET", pct.toInt()))
                            },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accentPrimary,
                                activeTrackColor = palette.accentPrimary,
                                inactiveTrackColor = palette.subCardFill
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeviceControlTile(
                        icon = Icons.Filled.FlashlightOn,
                        label = if (uiState.telemetry.isFlashlightOn) "Torch ON" else "Torch OFF",
                        status = if (uiState.telemetry.hasFlashlight) "Available" else "Unsupported",
                        enabled = uiState.telemetry.hasFlashlight
                    ) {
                        onRunAction(JarvisAction.ToggleFlashlight(!uiState.telemetry.isFlashlightOn))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.Pause,
                        label = "Play / Pause",
                        status = "Available"
                    ) {
                        onRunAction(JarvisAction.MediaPlayback("PLAY_PAUSE"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.SkipNext,
                        label = "Next Track",
                        status = "Available"
                    ) {
                        onRunAction(JarvisAction.MediaPlayback("NEXT"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.Home,
                        label = "Home Screen",
                        status = if (uiState.permissions.accessibilityEnabled) "Accessibility" else "Intent"
                    ) {
                        onRunAction(JarvisAction.GoHome())
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.Wifi,
                        label = "Wi-Fi",
                        status = "Settings"
                    ) {
                        onRunAction(JarvisAction.OpenSystemSetting("WIFI", "Wi-Fi Settings", "Network"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.Bluetooth,
                        label = "Bluetooth",
                        status = "Settings"
                    ) {
                        onRunAction(JarvisAction.OpenSystemSetting("BLUETOOTH", "Bluetooth Settings", "Wireless"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.LocationOn,
                        label = "Location",
                        status = "Settings"
                    ) {
                        onRunAction(JarvisAction.OpenSystemSetting("LOCATION", "Location Settings", "GPS"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.BrightnessHigh,
                        label = "Display",
                        status = "Settings"
                    ) {
                        onRunAction(JarvisAction.OpenSystemSetting("DISPLAY", "Display Settings", "Brightness"))
                    }

                    DeviceControlTile(
                        icon = Icons.Filled.DoNotDisturb,
                        label = "Do Not Disturb",
                        status = if (uiState.permissions.dndPolicyGranted) "Authorized" else "Needs Permission"
                    ) {
                        if (uiState.permissions.dndPolicyGranted) {
                            onRunAction(JarvisAction.SetDoNotDisturb(true))
                        } else {
                            onOpenDndSettings()
                        }
                    }
                }
            }

            // 4. Custom Voice Commands
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("CUSTOM VOICE COMMANDS", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    HudPillButton(
                        text = "+ Add",
                        testTag = "add_custom_command_btn",
                        onClick = { showAddDialog = true }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (uiState.customCommands.isEmpty()) {
                    Text(
                        text = "Create custom phrases like \"Night Protocol\" -> Flashlight Off or \"Work Mode\" -> Open Chrome.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                } else {
                    uiState.customCommands.forEach { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.subCardFill)
                                .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("\"${cmd.triggerPhrase}\"", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                                Text("${cmd.actionType} ${cmd.actionPayload}".trim(), style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                            }
                            IconButton(onClick = { onDeleteCustomCommand(cmd.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete custom command", tint = palette.danger)
                            }
                        }
                    }
                }
            }

            // 5. Special Android Access Status
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("SPECIAL SYSTEM ACCESS", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                AccessStatusRow(
                    title = "Accessibility UI Helper",
                    granted = uiState.permissions.accessibilityEnabled,
                    onConfigure = onOpenAccessibilitySettings
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 6.dp))
                AccessStatusRow(
                    title = "Notification Reader Access",
                    granted = uiState.permissions.notificationListenerEnabled,
                    onConfigure = onOpenNotificationSettings
                )
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 6.dp))
                AccessStatusRow(
                    title = "Do Not Disturb Policy Access",
                    granted = uiState.permissions.dndPolicyGranted,
                    onConfigure = onOpenDndSettings
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showAddDialog) {
        val actionTypes = listOf("OPEN_APP", "FLASHLIGHT", "OPEN_SETTING", "VOLUME", "WEB_SEARCH")
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = palette.panelFillBottom,
            title = { Text("New Custom Voice Command", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPhrase,
                        onValueChange = { newPhrase = it },
                        label = { Text("Voice Trigger (e.g. Launch Video)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        actionTypes.forEach { t ->
                            val sel = newType == t
                            Surface(
                                onClick = { newType = t },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) palette.accentPrimary.copy(alpha = 0.25f) else palette.subCardFill,
                                border = BorderStroke(1.dp, if (sel) palette.accentPrimary else palette.divider)
                            ) {
                                Text(t, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newPayload,
                        onValueChange = { newPayload = it },
                        label = { Text("Target / Value (e.g. YouTube, ON, WIFI)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPhrase.isNotBlank()) {
                            onAddCustomCommand(newPhrase, newType, newPayload)
                            newPhrase = ""
                            newPayload = ""
                            showAddDialog = false
                        }
                    }
                ) {
                    Text("Save", color = palette.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DeviceControlTile(
    icon: ImageVector,
    label: String,
    status: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = palette.subCardFill,
        border = BorderStroke(1.dp, if (enabled) palette.accentSecondary.copy(alpha = 0.65f) else palette.divider)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (enabled) palette.accentPrimary else palette.textMuted, modifier = Modifier.size(18.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) palette.textPrimary else palette.textMuted)
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (status) {
                        "Available", "Authorized", "Accessibility" -> palette.success
                        "Needs Permission" -> palette.warning
                        "Unsupported" -> palette.danger
                        else -> palette.textSecondary
                    }
                )
            }
        }
    }
}

@Composable
private fun AccessStatusRow(
    title: String,
    granted: Boolean,
    onConfigure: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onConfigure)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(
                text = if (granted) "Authorized" else "Requires Permission (Tap to open Settings)",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) palette.success else palette.warning
            )
        }
        HudPillButton(
            text = if (granted) "Manage" else "Enable",
            testTag = "access_${title.lowercase().replace(' ', '_')}",
            onClick = onConfigure
        )
    }
}
