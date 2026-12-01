package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GameGenre
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroActionType
import com.example.data.model.MacroSequence
import com.example.data.model.MacroStep
import com.example.data.model.SteeringCurveType
import com.example.engine.KeymapRuntimeEngine
import com.example.ui.components.GenrePill
import com.example.ui.components.HardwarePanel
import com.example.ui.components.KeycapBadge
import com.example.ui.components.MachinedSliderRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusLedChip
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
import kotlin.math.roundToInt

@Composable
fun MacrosAndTuningScreen(
    state: KeymapperUiState,
    onSaveMacro: (MacroSequence) -> Unit,
    onDeleteMacro: (Long) -> Unit,
    onSimulateMacro: (MacroSequence) -> Unit,
    onUpdateProfile: (KeymapProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Macros, 1 = Genre Pro Tuning
    var editingMacro by remember { mutableStateOf<MacroSequence?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteVoid)
    ) {
        // Top Segmented Mode Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                label = { Text("Combo Macros (${state.macros.size})") },
                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrecisionAmberContainer,
                    selectedLabelColor = PrecisionAmber,
                    selectedLeadingIconColor = PrecisionAmber
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_combo_macros")
            )
            FilterChip(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                label = { Text("Pro Genre Tuning") },
                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrecisionAmberContainer,
                    selectedLabelColor = PrecisionAmber,
                    selectedLeadingIconColor = PrecisionAmber
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_pro_tuning")
            )
        }

        if (selectedSection == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HardwarePanel {
                        SectionHeader(
                            title = "Multi-Step Combo Sequencer",
                            subtitle = "Chain taps, holds, swipes, and millisecond delays for fighting combos & quick peeks",
                            trailing = {
                                Button(
                                    onClick = {
                                        editingMacro = MacroSequence(
                                            name = "New Combo Macro",
                                            genre = state.activeProfile?.genre ?: GameGenre.FIGHTING,
                                            triggerKeyCode = KeyEvent.KEYCODE_T,
                                            triggerKeyLabel = "T",
                                            steps = listOf(
                                                MacroStep(orderIndex = 0, actionType = MacroActionType.TAP, label = "Input 1", durationMs = 35, delayAfterMs = 40),
                                                MacroStep(orderIndex = 1, actionType = MacroActionType.SWIPE, label = "Dash Cancel", durationMs = 50, delayAfterMs = 25)
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrecisionAmber,
                                        contentColor = OnPrecisionAmber
                                    ),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .testTag("create_macro_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New Macro", fontWeight = FontWeight.Bold)
                                }
                            }
                        )
                    }
                }

                items(state.macros, key = { it.id }) { macro ->
                    val isRunning = state.telemetry.activeMacroName == macro.name
                    MacroCard(
                        macro = macro,
                        isRunning = isRunning,
                        onSimulate = { onSimulateMacro(macro) },
                        onEdit = { editingMacro = macro },
                        onDelete = { onDeleteMacro(macro.id) }
                    )
                }
            }
        } else {
            val activeProfile = state.activeProfile
            if (activeProfile != null) {
                ProGenreTuningDeck(
                    profile = activeProfile,
                    onUpdateProfile = onUpdateProfile
                )
            }
        }
    }

    editingMacro?.let { draft ->
        MacroEditorDialog(
            initial = draft,
            onDismiss = { editingMacro = null },
            onSave = { saved ->
                onSaveMacro(saved)
                editingMacro = null
            }
        )
    }
}

@Composable
private fun MacroCard(
    macro: MacroSequence,
    isRunning: Boolean,
    onSimulate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val totalMs = macro.steps.sumOf { it.durationMs + it.delayAfterMs }
    HardwarePanel(
        borderColor = if (isRunning) SignalEmerald else GraphiteBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                KeycapBadge(text = macro.triggerKeyLabel, highlighted = isRunning)
                Column {
                    Text(
                        text = macro.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GenrePill(macro.genre)
                        Text(
                            text = "${macro.steps.size} steps • ${totalMs}ms • ±${macro.humanizeJitterMs}ms",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
            if (isRunning) {
                StatusLedChip(label = "RUNNING", active = true, activeColor = SignalEmerald)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Visual Horizontal Timeline
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(macro.steps) { step ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GraphiteWell)
                        .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${step.orderIndex + 1}. ${step.actionType.label.uppercase()}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = PrecisionAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = step.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "${step.durationMs}ms / +${step.delayAfterMs}ms",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onSimulate,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("simulate_macro_${macro.id}"),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalEmerald.copy(alpha = 0.2f),
                    contentColor = SignalEmerald
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Simulate Live", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("edit_macro_${macro.id}"),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, GraphiteBorder)
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit macro", tint = PrecisionAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit", color = PrecisionAmber)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_macro_${macro.id}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete macro", tint = HardwareCrimson)
            }
        }
    }
}

@Composable
private fun ProGenreTuningDeck(
    profile: KeymapProfile,
    onUpdateProfile: (KeymapProfile) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. FPS Aiming, Recoil Stabilizer & WASD Smart Sprint
        item {
            HardwarePanel {
                SectionHeader(
                    title = "FPS Mouse Look & Recoil Stabilizer",
                    subtitle = "Anti-Drift Auto-Recenter + calibrated vertical recoil drift while firing (${profile.name})",
                    trailing = { GenrePill(GameGenre.FPS) }
                )
                Spacer(Modifier.height(10.dp))
                MachinedSliderRow(
                    label = "Horizontal Aim Sensitivity (X)",
                    valueText = "${String.format("%.2f", profile.mouseSensitivityX)}x",
                    value = profile.mouseSensitivityX,
                    valueRange = 0.3f..3.5f,
                    onValueChange = { onUpdateProfile(profile.copy(mouseSensitivityX = it)) },
                    accentColor = ScopeCyan
                )
                MachinedSliderRow(
                    label = "Vertical Aim Sensitivity (Y)",
                    valueText = "${String.format("%.2f", profile.mouseSensitivityY)}x",
                    value = profile.mouseSensitivityY,
                    valueRange = 0.3f..3.5f,
                    onValueChange = { onUpdateProfile(profile.copy(mouseSensitivityY = it)) },
                    accentColor = ScopeCyan
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Adaptive Vertical Recoil Stabilizer", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Counteracts vertical muzzle climb while holding Turbo Fire", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = profile.recoilEnabled,
                        onCheckedChange = { onUpdateProfile(profile.copy(recoilEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = OnPrecisionAmber, checkedTrackColor = PrecisionAmber),
                        modifier = Modifier.testTag("toggle_recoil_stabilizer")
                    )
                }
                if (profile.recoilEnabled) {
                    Spacer(Modifier.height(6.dp))
                    MachinedSliderRow(
                        label = "Recoil Pull Strength",
                        valueText = "${(profile.recoilStrength * 100).roundToInt()}%",
                        value = profile.recoilStrength,
                        valueRange = 0.05f..1.0f,
                        onValueChange = { onUpdateProfile(profile.copy(recoilStrength = it)) },
                        accentColor = HardwareCrimson
                    )
                }
                Spacer(Modifier.height(4.dp))
                MachinedSliderRow(
                    label = "WASD Smart Sprint-Extend (Shift)",
                    valueText = "${String.format("%.2f", profile.sprintExtendFactor)}x radius",
                    value = profile.sprintExtendFactor,
                    valueRange = 1.0f..2.0f,
                    onValueChange = { onUpdateProfile(profile.copy(sprintExtendFactor = it)) }
                )
            }
        }

        // 2. Racing Smooth Analog Steering Curve Visualizer
        item {
            HardwarePanel {
                SectionHeader(
                    title = "Racing Analog Steering Curve",
                    subtitle = "Converts digital A/D taps into smooth progressive thumbstick steering",
                    trailing = { GenrePill(GameGenre.RACING) }
                )
                Spacer(Modifier.height(10.dp))

                // Curve Type Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SteeringCurveType.entries.forEach { curve ->
                        FilterChip(
                            selected = profile.racingCurveType == curve,
                            onClick = { onUpdateProfile(profile.copy(racingCurveType = curve)) },
                            label = { Text(curve.label.substringBefore(" ")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = SignalEmerald
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("curve_${curve.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Live Oscilloscope Curve Graph
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteWell)
                        .border(1.dp, GraphiteBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Axes
                        drawLine(GraphiteBorder, Offset(0f, size.height), Offset(size.width, size.height), 1.5f)
                        drawLine(GraphiteBorder, Offset(0f, 0f), Offset(0f, size.height), 1.5f)
                        // Linear reference dashed diagonal
                        drawLine(
                            TextMuted.copy(alpha = 0.4f),
                            Offset(0f, size.height),
                            Offset(size.width, 0f),
                            1.5f
                        )
                        // Curve path
                        val path = Path()
                        val steps = 40
                        for (i in 0..steps) {
                            val t = i / steps.toFloat()
                            val yVal = KeymapRuntimeEngine.applySteeringCurve(t, profile.racingCurveType)
                            val px = t * size.width
                            val py = size.height * (1f - yVal)
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(
                            path = path,
                            color = SignalEmerald,
                            style = Stroke(width = 4f, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = profile.racingCurveType.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalEmerald,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    Text(
                        text = "INPUT → STEER OUTPUT",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }

                Spacer(Modifier.height(10.dp))
                MachinedSliderRow(
                    label = "Steering Ramp-In Time",
                    valueText = "${profile.racingRampMs} ms",
                    value = profile.racingRampMs.toFloat(),
                    valueRange = 60f..500f,
                    onValueChange = { onUpdateProfile(profile.copy(racingRampMs = it.roundToInt())) },
                    accentColor = SignalEmerald
                )
                MachinedSliderRow(
                    label = "Self-Centering Spring Return",
                    valueText = "${String.format("%.1f", profile.racingReturnSpeed)}x",
                    value = profile.racingReturnSpeed,
                    valueRange = 0.6f..3.5f,
                    onValueChange = { onUpdateProfile(profile.copy(racingReturnSpeed = it)) },
                    accentColor = SignalEmerald
                )
            }
        }

        // 3. MOBA Smart Radial Skill-Shot Tuning
        item {
            HardwarePanel {
                SectionHeader(
                    title = "MOBA Smart Radial Skill-Shot",
                    subtitle = "Hold Q/E/R to aim along cursor vector, release to cast, or right-click to abort",
                    trailing = { GenrePill(GameGenre.MOBA) }
                )
                Spacer(Modifier.height(10.dp))
                MachinedSliderRow(
                    label = "Skill-Shot Drag Cast Radius",
                    valueText = "${(profile.mobaCastRadius * 100).roundToInt()}% screen",
                    value = profile.mobaCastRadius,
                    valueRange = 0.06f..0.26f,
                    onValueChange = { onUpdateProfile(profile.copy(mobaCastRadius = it)) },
                    accentColor = ScopeCyan
                )
            }
        }
    }
}

@Composable
private fun MacroEditorDialog(
    initial: MacroSequence,
    onDismiss: () -> Unit,
    onSave: (MacroSequence) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var triggerKeyCode by remember { mutableIntStateOf(initial.triggerKeyCode) }
    var triggerKeyLabel by remember { mutableStateOf(initial.triggerKeyLabel) }
    var loopWhileHeld by remember { mutableStateOf(initial.loopWhileHeld) }
    val steps = remember { mutableStateListOf<MacroStep>().apply { addAll(initial.steps) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Text(
                text = if (initial.id == 0L) "New Combo Macro" else "Edit Combo Macro",
                style = MaterialTheme.typography.headlineSmall,
                color = PrecisionAmber
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Macro Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("TRIGGER KEY", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val keyChoices = listOf(
                        KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_V,
                        KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2
                    )
                    items(keyChoices) { code ->
                        val lbl = KeyCodeCatalog.labelForKeyCode(code)
                        KeycapBadge(
                            text = lbl,
                            highlighted = triggerKeyCode == code,
                            onClick = {
                                triggerKeyCode = code
                                triggerKeyLabel = lbl
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Loop while trigger key is held", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Switch(checked = loopWhileHeld, onCheckedChange = { loopWhileHeld = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("STEPS (${steps.size})", style = MaterialTheme.typography.labelSmall, color = PrecisionAmber)
                    TextButton(onClick = {
                        steps.add(
                            MacroStep(
                                orderIndex = steps.size,
                                actionType = MacroActionType.TAP,
                                label = "Step ${steps.size + 1}",
                                durationMs = 40,
                                delayAfterMs = 35
                            )
                        )
                    }) {
                        Text("+ Add Step", color = PrecisionAmber)
                    }
                }

                steps.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphiteWell)
                            .border(1.dp, GraphiteBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${step.actionType.label} — ${step.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Dur ${step.durationMs}ms • Wait ${step.delayAfterMs}ms",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Row {
                            TextButton(
                                onClick = {
                                    val nextType = MacroActionType.entries[(step.actionType.ordinal + 1) % MacroActionType.entries.size]
                                    steps[idx] = step.copy(actionType = nextType)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text(step.actionType.label, color = ScopeCyan, style = MaterialTheme.typography.labelSmall)
                            }
                            if (steps.size > 1) {
                                IconButton(onClick = { steps.removeAt(idx) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove step", tint = HardwareCrimson, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim().ifEmpty { "Combo Macro" },
                            triggerKeyCode = triggerKeyCode,
                            triggerKeyLabel = triggerKeyLabel,
                            loopWhileHeld = loopWhileHeld,
                            steps = steps.mapIndexed { idx, s -> s.copy(orderIndex = idx) }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrecisionAmber, contentColor = OnPrecisionAmber)
            ) {
                Text("Save Macro", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
