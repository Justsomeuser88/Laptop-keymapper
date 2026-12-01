package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ScrcpyConfig
import com.example.engine.ScrcpyCommandGenerator
import com.example.ui.components.HardwarePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusLedChip
import com.example.ui.components.TelemetryMetricBox
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.GraphiteElevated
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScrcpyUsbScreen(
    state: KeymapperUiState,
    onToggleUsbBridge: () -> Unit,
    onSendLoopbackPing: () -> Unit,
    onUpdateScrcpyConfig: (ScrcpyConfig) -> Unit,
    onExportPythonScript: () -> Unit,
    onRefreshDevices: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val config = state.preferences.scrcpyConfig
    val tel = state.telemetry
    val scrcpyCmd = remember(config) { ScrcpyCommandGenerator.buildScrcpyCommand(config) }
    val adbFwdCmd = remember(config.tcpBridgePort) {
        ScrcpyCommandGenerator.buildAdbForwardCommand(config.tcpBridgePort)
    }
    val pythonScript = remember(config.tcpBridgePort) {
        ScrcpyCommandGenerator.buildPythonBridgeScript(config.tcpBridgePort)
    }
    var showScriptCode by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteVoid),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live USB ADB Socket Bridge Server
        item {
            HardwarePanel(
                borderColor = if (tel.usbBridgeClientConnected) SignalEmerald else if (tel.usbBridgeRunning) PrecisionAmber else GraphiteBorder
            ) {
                SectionHeader(
                    title = "USB ADB Socket Bridge",
                    subtitle = "Sub-2ms raw mouse delta + keyboard tunnel over the exact same USB cable as scrcpy",
                    trailing = {
                        StatusLedChip(
                            label = when {
                                tel.usbBridgeClientConnected -> "CONNECTED"
                                tel.usbBridgeRunning -> "LISTENING"
                                else -> "OFFLINE"
                            },
                            active = tel.usbBridgeRunning,
                            activeColor = if (tel.usbBridgeClientConnected) SignalEmerald else PrecisionAmber
                        )
                    }
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryMetricBox(
                        label = "RTT Ping",
                        value = if (tel.latencyMs > 0f) String.format("%.2f", tel.latencyMs) else "--",
                        unit = "ms",
                        accentColor = SignalEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricBox(
                        label = "Jitter",
                        value = if (tel.jitterMs > 0f) String.format("%.2f", tel.jitterMs) else "--",
                        unit = "ms",
                        accentColor = ScopeCyan,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricBox(
                        label = "Packets",
                        value = "${tel.packetsProcessed}",
                        accentColor = PrecisionAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onToggleUsbBridge,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("usb_bridge_toggle_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (tel.usbBridgeRunning) HardwareCrimson else PrecisionAmber,
                            contentColor = if (tel.usbBridgeRunning) Color.White else OnPrecisionAmber
                        )
                    ) {
                        Icon(
                            imageVector = if (tel.usbBridgeRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (tel.usbBridgeRunning) "STOP BRIDGE" else "START USB BRIDGE",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onSendLoopbackPing,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("usb_loopback_ping_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.NetworkPing, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ping Test", color = SignalEmerald)
                    }
                }
            }
        }

        // 2. scrcpy Pro Command Builder (Solves physical keyboard/mouse detection!)
        item {
            HardwarePanel {
                SectionHeader(
                    title = "scrcpy UHID Command Studio",
                    subtitle = "Enable --keyboard=uhid & --mouse=uhid so Android sees a real USB HID keyboard & mouse over scrcpy"
                )
                Spacer(Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ScrcpyFlagChip("UHID Keyboard", config.uhidKeyboard) {
                        onUpdateScrcpyConfig(config.copy(uhidKeyboard = !config.uhidKeyboard))
                    }
                    ScrcpyFlagChip("UHID Mouse", config.uhidMouse) {
                        onUpdateScrcpyConfig(config.copy(uhidMouse = !config.uhidMouse))
                    }
                    ScrcpyFlagChip("UHID Gamepad", config.uhidGamepad) {
                        onUpdateScrcpyConfig(config.copy(uhidGamepad = !config.uhidGamepad))
                    }
                    ScrcpyFlagChip("${config.maxFps} FPS", true) {
                        val nextFps = when (config.maxFps) {
                            60 -> 90
                            90 -> 120
                            else -> 60
                        }
                        onUpdateScrcpyConfig(config.copy(maxFps = nextFps))
                    }
                    ScrcpyFlagChip("${config.videoBitrateMbps}M Bitrate", true) {
                        val nextBit = when (config.videoBitrateMbps) {
                            8 -> 16
                            16 -> 24
                            else -> 8
                        }
                        onUpdateScrcpyConfig(config.copy(videoBitrateMbps = nextBit))
                    }
                    ScrcpyFlagChip("Screen Off", config.turnScreenOff) {
                        onUpdateScrcpyConfig(config.copy(turnScreenOff = !config.turnScreenOff))
                    }
                    ScrcpyFlagChip("Stay Awake", config.stayAwake) {
                        onUpdateScrcpyConfig(config.copy(stayAwake = !config.stayAwake))
                    }
                    ScrcpyFlagChip("No Audio", config.noAudio) {
                        onUpdateScrcpyConfig(config.copy(noAudio = !config.noAudio))
                    }
                    ScrcpyFlagChip("Fullscreen", config.fullscreen) {
                        onUpdateScrcpyConfig(config.copy(fullscreen = !config.fullscreen))
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Terminal Preview Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteWell)
                        .border(1.dp, GraphiteBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "$ $scrcpyCmd",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = PrecisionAmber
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(scrcpyCmd))
                            onShowMessage("Copied scrcpy UHID command to clipboard")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("copy_scrcpy_cmd_button"),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrecisionAmber, contentColor = OnPrecisionAmber)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy scrcpy Cmd", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(ScrcpyCommandGenerator.buildOneClickLauncherCommand(config)))
                            onShowMessage("Copied 1-click ADB + scrcpy launch command")
                        },
                        modifier = Modifier
                            .height(46.dp)
                            .testTag("copy_adb_forward_button"),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ScopeCyan.copy(alpha = 0.6f))
                    ) {
                        Text("1-Click ADB+scrcpy", color = ScopeCyan)
                    }
                }
            }
        }

        // 3. Laptop USB Companion Bridge Script (Zero-Install Python)
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Laptop USB Companion Script",
                    subtitle = "Optional raw FPS mouse-look & sub-2ms USB input bridge (Windows / macOS / Linux)",
                    trailing = {
                        IconButton(
                            onClick = { showScriptCode = !showScriptCode },
                            modifier = Modifier.testTag("toggle_script_preview_button")
                        ) {
                            Icon(Icons.Default.Code, contentDescription = "Toggle Python bridge source preview", tint = PrecisionAmber)
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteWell)
                        .border(1.dp, GraphiteBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("1. Plug phone into laptop via USB & run: $adbFwdCmd", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    Text("2. Install once on laptop: pip install pynput", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("3. Launch: python pc_keymapper_bridge.py", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                }

                AnimatedVisibility(visible = showScriptCode) {
                    Column(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphiteElevated)
                            .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = pythonScript.lines().take(28).joinToString("\n") + "\n# ... (copy or export full 135-line script)",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = ScopeCyan
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(pythonScript))
                            onShowMessage("Copied pc_keymapper_bridge.py to clipboard")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("copy_bridge_script_button"),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Script", color = TextPrimary)
                    }
                    Button(
                        onClick = onExportPythonScript,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("export_bridge_script_button"),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrecisionAmberContainer, contentColor = PrecisionAmber)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save .py File", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Detected Input Devices & Live Packet Log
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Detected Input Devices",
                    subtitle = "Physical USB, scrcpy UHID, and Virtual input devices registered on Android",
                    trailing = {
                        IconButton(onClick = onRefreshDevices, modifier = Modifier.testTag("scan_devices_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = "Rescan input devices", tint = PrecisionAmber)
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))

                val devices = state.readiness.connectedDevices
                if (devices.isEmpty()) {
                    Text(
                        text = "No external keyboard/mouse detected yet. Connect laptop with scrcpy --keyboard=uhid or start the USB Bridge above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        devices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(GraphiteWell)
                                    .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Keyboard, contentDescription = null, tint = PrecisionAmber, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(dev.name, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "ID ${dev.id} • VID:${dev.vendorId} PID:${dev.productId}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                }
                                StatusLedChip(
                                    label = when {
                                        dev.isUhidLikely -> "UHID"
                                        dev.isVirtual -> "VIRTUAL"
                                        else -> "USB/BT"
                                    },
                                    active = true,
                                    activeColor = if (dev.isUhidLikely) SignalEmerald else ScopeCyan
                                )
                            }
                        }
                    }
                }

                if (tel.recentLogs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("LIVE PACKET MONITOR", style = MaterialTheme.typography.labelSmall, color = PrecisionAmber)
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphiteWell)
                            .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        tel.recentLogs.take(8).forEach { log ->
                            val latSuffix = log.latencyMs?.let { " [${String.format("%.1f", it)}ms]" }.orEmpty()
                            Text(
                                text = "[${log.source.label}] ${log.summary}$latSuffix",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrcpyFlagChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PrecisionAmberContainer,
            selectedLabelColor = PrecisionAmber
        )
    )
}
