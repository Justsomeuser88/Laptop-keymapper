package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GenrePill
import com.example.ui.components.HardwarePanel
import com.example.ui.components.KeycapBadge
import com.example.ui.components.MachinedSliderRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusLedChip
import com.example.ui.components.TelemetryMetricBox
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteVoid
import com.example.ui.theme.GraphiteWell
import com.example.ui.theme.HardwareCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OnPrecisionAmber
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.PrecisionAmberContainer
import com.example.ui.theme.ScopeCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.KeymapperUiState

@Composable
fun CockpitScreen(
    state: KeymapperUiState,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleFloatingHud: () -> Unit,
    onToggleUsbBridge: () -> Unit,
    onToggleShowKeys: () -> Unit,
    onHudOpacityChanged: (Float) -> Unit,
    onPanicRelease: () -> Unit,
    onSelectProfile: (Long) -> Unit,
    onOpenSandbox: () -> Unit,
    onOpenUsbSetup: () -> Unit,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tel = state.telemetry
    val overlay = state.overlayState
    val readiness = state.readiness
    val activeProfile = state.activeProfile

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteVoid),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hardware Hero Banner Deck
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(174.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, GraphiteBorder, RoundedCornerShape(14.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cockpit_hero_1796102230267),
                    contentDescription = "PC Keymapper Keys matte graphite gaming deck",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x880E1012),
                                    Color(0xCC0E1012),
                                    Color(0xF50E1012)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusLedChip(
                            label = if (tel.overlayRunning) "HUD ACTIVE" else "ENGINE STANDBY",
                            active = tel.overlayRunning,
                            activeColor = PrecisionAmber
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusLedChip(
                                label = tel.activeSource.label,
                                active = tel.accessibilityConnected || tel.usbBridgeRunning,
                                activeColor = SignalEmerald
                            )
                            IconButton(
                                onClick = onRefreshStatus,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("refresh_status_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh system permissions and USB devices",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Column {
                        Text(
                            text = "PC KEYMAPPER KEYS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Seamless scrcpy UHID + USB ADB Engine • Zero-Lag Multi-Touch",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 2. Master Floating HUD Control Deck
        item {
            HardwarePanel(
                borderColor = if (tel.overlayRunning) PrecisionAmber.copy(alpha = 0.65f) else GraphiteBorder
            ) {
                SectionHeader(
                    title = "In-Game Floating HUD",
                    subtitle = "Edit key positions, add controls, and hide/show keys live over any game",
                    trailing = {
                        StatusLedChip(
                            label = if (overlay.showKeyBadges) "KEYS SHOWN" else "GHOST MODE",
                            active = overlay.showKeyBadges,
                            activeColor = PrecisionAmber
                        )
                    }
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onToggleFloatingHud,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("launch_floating_hud_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (tel.overlayRunning) HardwareCrimson else PrecisionAmber,
                            contentColor = if (tel.overlayRunning) Color.White else OnPrecisionAmber
                        )
                    ) {
                        Icon(
                            imageVector = if (tel.overlayRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (tel.overlayRunning) "STOP FLOATING HUD" else "LAUNCH FLOATING HUD",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FilledTonalButton(
                        onClick = onToggleShowKeys,
                        modifier = Modifier
                            .weight(0.8f)
                            .height(50.dp)
                            .testTag("toggle_ghost_mode_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GraphiteElevated,
                            contentColor = if (overlay.showKeyBadges) PrecisionAmber else TextSecondary
                        )
                    ) {
                        Icon(
                            imageVector = if (overlay.showKeyBadges) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle show or hide key overlay",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (overlay.showKeyBadges) "HIDE" else "SHOW",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                MachinedSliderRow(
                    label = "Overlay Key Opacity",
                    valueText = "${(overlay.hudOpacity * 100).toInt()}%",
                    value = overlay.hudOpacity,
                    valueRange = 0f..1f,
                    onValueChange = onHudOpacityChanged
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSandbox,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_touch_sandbox_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ScopeCyan.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = ScopeCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Touch Sandbox & Editor", color = ScopeCyan)
                    }

                    OutlinedButton(
                        onClick = onPanicRelease,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("panic_release_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HardwareCrimson.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Clear all stuck virtual touches",
                            tint = HardwareCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Panic", color = HardwareCrimson)
                    }
                }
            }
        }

        // 3. System Readiness Deck (3 Hardware Switches)
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Hardware & System Readiness",
                    subtitle = "Enable Overlay + Accessibility for scrcpy UHID & virtual key capture"
                )
                Spacer(Modifier.height(12.dp))

                ReadinessSwitchRow(
                    icon = Icons.Default.Layers,
                    title = "Floating Window Overlay",
                    detail = if (readiness.hasOverlayPermission) {
                        "Granted — live in-game HUD ready"
                    } else {
                        "Required to show & edit keys over games"
                    },
                    isReady = readiness.hasOverlayPermission,
                    actionLabel = if (readiness.hasOverlayPermission) "READY" else "GRANT",
                    testTag = "readiness_overlay_row",
                    onClick = onRequestOverlayPermission
                )
                Spacer(Modifier.height(8.dp))

                ReadinessSwitchRow(
                    icon = Icons.Default.AccessibilityNew,
                    title = "Accessibility Touch Engine",
                    detail = if (readiness.isAccessibilityEnabled) {
                        "Active — captures UHID & virtual scrcpy keys"
                    } else {
                        "Enable 'PC Keymapper Keys' in Accessibility"
                    },
                    isReady = readiness.isAccessibilityEnabled,
                    actionLabel = if (readiness.isAccessibilityEnabled) "ACTIVE" else "ENABLE",
                    testTag = "readiness_accessibility_row",
                    onClick = onOpenAccessibilitySettings
                )
                Spacer(Modifier.height(8.dp))

                ReadinessSwitchRow(
                    icon = Icons.Default.Usb,
                    title = "USB ADB Socket Bridge",
                    detail = when {
                        tel.usbBridgeClientConnected -> "Laptop connected on 127.0.0.1:${tel.usbBridgePort}"
                        tel.usbBridgeRunning -> "Listening on port ${tel.usbBridgePort} (awaiting laptop)"
                        else -> "Optional sub-2ms raw mouse & keyboard USB tunnel"
                    },
                    isReady = tel.usbBridgeRunning,
                    actionLabel = if (tel.usbBridgeRunning) "STOP" else "START",
                    testTag = "readiness_usb_bridge_row",
                    onClick = onToggleUsbBridge
                )
            }
        }

        // 4. Live Telemetry Strip
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Live Input Telemetry",
                    subtitle = "Real-time USB loop timing, polling rate, and active virtual pointers",
                    trailing = {
                        Text(
                            text = "F9 GHOST • F10 PANIC",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryMetricBox(
                        label = "Latency",
                        value = if (tel.latencyMs > 0f) String.format("%.1f", tel.latencyMs) else "--",
                        unit = "ms",
                        accentColor = SignalEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricBox(
                        label = "Polling",
                        value = "${tel.pollingHz}",
                        unit = "Hz",
                        accentColor = PrecisionAmber,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricBox(
                        label = "Touches",
                        value = "${tel.activeTouches.size}",
                        unit = "pts",
                        accentColor = ScopeCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                AnimatedVisibility(visible = tel.pressedKeyCodes.isNotEmpty() || tel.activeMacroName != null) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ACTIVE:",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            tel.pressedKeyCodes.take(5).forEach { code ->
                                KeycapBadge(
                                    text = com.example.data.model.KeyCodeCatalog.labelForKeyCode(code),
                                    highlighted = true
                                )
                            }
                            tel.activeMacroName?.let { macroName ->
                                StatusLedChip(label = "MACRO: $macroName", active = true, activeColor = HardwareCrimson)
                            }
                        }
                    }
                }
            }
        }

        // 5. Active Game Profile & Quick Switcher
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Active Game Profile",
                    subtitle = activeProfile?.let {
                        "${it.name} • ${state.activeBindings.size} mapped controls"
                    } ?: "Select a profile to load",
                    trailing = {
                        activeProfile?.let { GenrePill(genre = it.genre) }
                    }
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.profiles, key = { it.id }) { profile ->
                        val selected = profile.id == activeProfile?.id
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectProfile(profile.id) }
                                .testTag("quick_profile_chip_${profile.id}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) PrecisionAmberContainer else GraphiteWell,
                            border = BorderStroke(
                                1.dp,
                                if (selected) PrecisionAmber else GraphiteBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GenrePill(profile.genre)
                                    Text(
                                        text = "${state.bindingCounts[profile.id] ?: 0} keys",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) PrecisionAmber else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenUsbSetup,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("goto_scrcpy_setup_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GraphiteElevated,
                            contentColor = TextPrimary
                        )
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = PrecisionAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("scrcpy UHID Setup")
                    }
                    FilledTonalButton(
                        onClick = onOpenSandbox,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_active_layout_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GraphiteElevated,
                            contentColor = TextPrimary
                        )
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = ScopeCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Key Layout")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessSwitchRow(
    icon: ImageVector,
    title: String,
    detail: String,
    isReady: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GraphiteWell)
            .border(
                1.dp,
                if (isReady) SignalEmerald.copy(alpha = 0.4f) else GraphiteBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isReady) SignalEmerald.copy(alpha = 0.16f) else GraphiteSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isReady) SignalEmerald else PrecisionAmber,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusLedChip(
            label = actionLabel,
            active = isReady,
            activeColor = SignalEmerald,
            inactiveColor = PrecisionAmber
        )
    }
}
