package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.KeyBinding
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.WidgetType
import com.example.ui.components.KeycapBadge
import com.example.ui.components.MachinedSliderRow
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SandboxEditorScreen(
    state: KeymapperUiState,
    onBack: () -> Unit,
    onAddWidget: (WidgetType) -> Unit,
    onUpdateBinding: (KeyBinding) -> Unit,
    onDeleteBinding: (Long) -> Unit,
    onToggleShowKeys: () -> Unit,
    onDispatchSandboxKey: (Int, Boolean) -> Unit,
    onDispatchSandboxMouseDelta: (Float, Float) -> Unit,
    onArmKeyCapture: ((Int, String) -> Unit) -> Unit,
    onCancelKeyCapture: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var isEditMode by remember { mutableStateOf(true) }
    var snapToGrid by remember { mutableStateOf(false) }
    var showAddBar by remember { mutableStateOf(false) }
    var inspectedBindingId by remember { mutableStateOf<Long?>(null) }
    var awaitingHardwareKey by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { onCancelKeyCapture() }
    }

    val bindings = state.activeBindings
    val inspectedBinding = bindings.firstOrNull { it.id == inspectedBindingId }
    val tel = state.telemetry
    val overlay = state.overlayState

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GraphiteVoid)
    ) {
        // Top Command Toolbar
        Surface(
            color = GraphiteSurface,
            border = BorderStroke(1.dp, GraphiteBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("sandbox_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Cockpit",
                                tint = TextPrimary
                            )
                        }
                        Column {
                            Text(
                                text = state.activeProfile?.name ?: "Layout Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isEditMode) {
                                    "EDIT MODE • Drag keys or tap to inspect"
                                } else {
                                    "LIVE SANDBOX • Press keys or drag aim pad"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isEditMode) PrecisionAmber else SignalEmerald
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { snapToGrid = !snapToGrid },
                            modifier = Modifier.testTag("toggle_snap_grid_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridOn,
                                contentDescription = "Toggle snap to alignment grid",
                                tint = if (snapToGrid) PrecisionAmber else TextSecondary
                            )
                        }
                        IconButton(
                            onClick = onToggleShowKeys,
                            modifier = Modifier.testTag("sandbox_toggle_keys_button")
                        ) {
                            Icon(
                                imageVector = if (overlay.showKeyBadges) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle show or hide keys",
                                tint = if (overlay.showKeyBadges) PrecisionAmber else TextMuted
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isEditMode,
                        onClick = { isEditMode = true },
                        label = { Text("Visual Edit") },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrecisionAmberContainer,
                            selectedLabelColor = PrecisionAmber,
                            selectedLeadingIconColor = PrecisionAmber
                        ),
                        modifier = Modifier.testTag("mode_edit_chip")
                    )
                    FilterChip(
                        selected = !isEditMode,
                        onClick = {
                            isEditMode = false
                            showAddBar = false
                            inspectedBindingId = null
                        },
                        label = { Text("Live Test") },
                        leadingIcon = {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalEmerald.copy(alpha = 0.2f),
                            selectedLabelColor = SignalEmerald,
                            selectedLeadingIconColor = SignalEmerald
                        ),
                        modifier = Modifier.testTag("mode_test_chip")
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            isEditMode = true
                            showAddBar = !showAddBar
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionAmber,
                            contentColor = OnPrecisionAmber
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("sandbox_add_key_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Key", style = MaterialTheme.typography.labelLarge)
                    }
                }

                if (showAddBar) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WidgetType.entries) { wt ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onAddWidget(wt)
                                        showAddBar = false
                                    }
                                    .testTag("add_widget_${wt.name.lowercase()}"),
                                shape = RoundedCornerShape(8.dp),
                                color = GraphiteWell,
                                border = BorderStroke(1.dp, PrecisionAmber.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(
                                        text = "+ ${wt.badgeCode}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PrecisionAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = wt.label,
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

        // Interactive Viewport Canvas
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GraphiteWell)
                .border(
                    1.dp,
                    if (isEditMode) PrecisionAmber.copy(alpha = 0.45f) else SignalEmerald.copy(alpha = 0.45f),
                    RoundedCornerShape(14.dp)
                )
                .pointerInput(isEditMode) {
                    if (!isEditMode) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDispatchSandboxMouseDelta(dragAmount.x * 1.4f, dragAmount.y * 1.4f)
                        }
                    }
                }
        ) {
            val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val minDimPx = minOf(canvasWidthPx, canvasHeightPx)
            val density = LocalDensity.current

            // Background grid + swipe vectors + live touch ripples + MOBA cursor crosshair
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = 12
                val rows = 8
                val gridColor = if (isEditMode) PrecisionAmber.copy(alpha = 0.11f) else GraphiteBorder.copy(alpha = 0.35f)
                for (i in 1 until cols) {
                    val x = size.width * i / cols
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                }
                for (j in 1 until rows) {
                    val y = size.height * j / rows
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }

                // Draw Swipe/MOBA vectors
                bindings.forEach { b ->
                    if (b.type == WidgetType.SWIPE_FLICK || b.type == WidgetType.MOBA_SKILL_SHOT) {
                        val start = Offset(b.xRatio * size.width, b.yRatio * size.height)
                        val end = Offset(b.endXRatio * size.width, b.endYRatio * size.height)
                        drawLine(
                            color = ScopeCyan.copy(alpha = 0.55f),
                            start = start,
                            end = end,
                            strokeWidth = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                        drawCircle(
                            color = if (b.type == WidgetType.MOBA_SKILL_SHOT) HardwareCrimson else ScopeCyan,
                            radius = 10f,
                            center = end,
                            style = Stroke(width = 2.5f)
                        )
                    }
                }

                // Draw live virtual cursor crosshair in Test Mode
                if (!isEditMode) {
                    val cx = tel.virtualCursorX * size.width
                    val cy = tel.virtualCursorY * size.height
                    drawLine(ScopeCyan.copy(alpha = 0.7f), Offset(cx - 14f, cy), Offset(cx + 14f, cy), 2f)
                    drawLine(ScopeCyan.copy(alpha = 0.7f), Offset(cx, cy - 14f), Offset(cx, cy + 14f), 2f)
                    drawCircle(ScopeCyan, 4f, Offset(cx, cy))
                }

                // Draw active synthetic touch points & drag trails
                tel.activeTouches.forEach { pt ->
                    val origin = Offset(pt.originXRatio * size.width, pt.originYRatio * size.height)
                    val target = Offset(pt.xRatio * size.width, pt.yRatio * size.height)
                    if (origin != target) {
                        drawLine(PrecisionAmber, origin, target, strokeWidth = 4f)
                    }
                    drawCircle(PrecisionAmber.copy(alpha = 0.25f), radius = 34f, center = target)
                    drawCircle(PrecisionAmber, radius = 14f, center = target)
                }
            }

            // Draggable / Testable Key Widgets
            if (overlay.showKeyBadges || isEditMode) {
                bindings.forEach { binding ->
                    val radiusPx = (binding.radiusRatio * minDimPx).coerceIn(40f, 150f)
                    val diameterDp = with(density) { (radiusPx * 2f).toDp() }
                    var localX by remember(binding.id, binding.xRatio) { mutableFloatStateOf(binding.xRatio) }
                    var localY by remember(binding.id, binding.yRatio) { mutableFloatStateOf(binding.yRatio) }

                    val isPressed = tel.pressedKeyCodes.contains(binding.primaryKeyCode) ||
                        (binding.type == WidgetType.WASD_STICK && (
                            tel.pressedKeyCodes.contains(binding.secondaryKeyUp) ||
                                tel.pressedKeyCodes.contains(binding.secondaryKeyDown) ||
                                tel.pressedKeyCodes.contains(binding.secondaryKeyLeft) ||
                                tel.pressedKeyCodes.contains(binding.secondaryKeyRight)
                            )) ||
                        (binding.type == WidgetType.RACING_STEER && (
                            tel.pressedKeyCodes.contains(binding.secondaryKeyLeft) ||
                                tel.pressedKeyCodes.contains(binding.secondaryKeyRight)
                            ))
                    val isSelected = inspectedBindingId == binding.id

                    val accent = when {
                        isPressed -> SignalEmerald
                        isSelected -> PrecisionAmber
                        binding.type == WidgetType.FPS_AIM_ANCHOR -> ScopeCyan
                        binding.type == WidgetType.MOBA_SKILL_SHOT -> ScopeCyan
                        binding.type == WidgetType.MACRO_TRIGGER -> HardwareCrimson
                        else -> PrecisionAmber
                    }

                    val shape = if (binding.type == WidgetType.RACING_STEER) RoundedCornerShape(14.dp) else CircleShape
                    val widthDp = if (binding.type == WidgetType.RACING_STEER) diameterDp * 1.45f else diameterDp
                    val heightDp = if (binding.type == WidgetType.RACING_STEER) diameterDp * 0.62f else diameterDp
                    val halfWPx = with(density) { (widthDp / 2).toPx() }
                    val halfHPx = with(density) { (heightDp / 2).toPx() }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (localX * canvasWidthPx - halfWPx).roundToInt(),
                                    y = (localY * canvasHeightPx - halfHPx).roundToInt()
                                )
                            }
                            .size(width = widthDp, height = heightDp)
                            .clip(shape)
                            .background(
                                if (isPressed) accent.copy(alpha = 0.34f)
                                else GraphiteSurface.copy(alpha = overlay.hudOpacity.coerceAtLeast(0.35f))
                            )
                            .border(if (isSelected || isPressed) 2.5.dp else 1.5.dp, accent, shape)
                            .pointerInput(binding.id, isEditMode, snapToGrid) {
                                if (isEditMode) {
                                    detectDragGestures(
                                        onDragEnd = {
                                            val snappedX = if (snapToGrid) (localX * 24f).roundToInt() / 24f else localX
                                            val snappedY = if (snapToGrid) (localY * 16f).roundToInt() / 16f else localY
                                            localX = snappedX.coerceIn(0.04f, 0.96f)
                                            localY = snappedY.coerceIn(0.05f, 0.95f)
                                            onUpdateBinding(binding.copy(xRatio = localX, yRatio = localY))
                                        }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        localX = (localX + dragAmount.x / canvasWidthPx).coerceIn(0.04f, 0.96f)
                                        localY = (localY + dragAmount.y / canvasHeightPx).coerceIn(0.05f, 0.95f)
                                    }
                                }
                            }
                            .pointerInput(binding.id, isEditMode) {
                                detectTapGestures(
                                    onTap = {
                                        if (isEditMode) {
                                            inspectedBindingId = binding.id
                                        } else {
                                            onDispatchSandboxKey(binding.primaryKeyCode, true)
                                            onDispatchSandboxKey(binding.primaryKeyCode, false)
                                        }
                                    }
                                )
                            }
                            .testTag("canvas_widget_${binding.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = binding.keyLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isPressed) SignalEmerald else TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (binding.labelOverride.isNotBlank()) {
                                Text(
                                    text = binding.labelOverride,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Bottom-left telemetry pill inside canvas
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusLedChip(
                    label = "${bindings.size} CONTROLS",
                    active = true,
                    activeColor = PrecisionAmber
                )
                if (!isEditMode) {
                    StatusLedChip(
                        label = "DRAG ANYWHERE TO TEST FPS AIM",
                        active = true,
                        activeColor = ScopeCyan
                    )
                }
            }
        }

        // Bottom Virtual Test Keypad Strip (for quick one-hand testing without physical keyboard)
        if (!isEditMode) {
            Surface(
                color = GraphiteSurface,
                border = BorderStroke(1.dp, GraphiteBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val testKeys = listOf(
                        KeyEvent.KEYCODE_W to "W",
                        KeyEvent.KEYCODE_A to "A",
                        KeyEvent.KEYCODE_S to "S",
                        KeyEvent.KEYCODE_D to "D",
                        KeyEvent.KEYCODE_SHIFT_LEFT to "SHIFT",
                        KeyCodeCatalog.MOUSE_LEFT to "LMB",
                        KeyCodeCatalog.MOUSE_RIGHT to "RMB",
                        KeyEvent.KEYCODE_SPACE to "SPACE",
                        KeyEvent.KEYCODE_Q to "Q",
                        KeyEvent.KEYCODE_E to "E",
                        KeyEvent.KEYCODE_R to "R",
                        KeyEvent.KEYCODE_U to "U",
                        KeyEvent.KEYCODE_O to "O"
                    )
                    items(testKeys) { (code, label) ->
                        val active = tel.pressedKeyCodes.contains(code)
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PrecisionAmber else GraphiteWell)
                                .border(1.dp, if (active) PrecisionAmber else GraphiteBorder, RoundedCornerShape(8.dp))
                                .pointerInput(code) {
                                    detectTapGestures(
                                        onPress = {
                                            onDispatchSandboxKey(code, true)
                                            tryAwaitRelease()
                                            onDispatchSandboxKey(code, false)
                                        }
                                    )
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (active) OnPrecisionAmber else TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet Inspector for Selected Binding
    if (inspectedBinding != null) {
        ModalBottomSheet(
            onDismissRequest = {
                awaitingHardwareKey = false
                onCancelKeyCapture()
                inspectedBindingId = null
            },
            containerColor = GraphiteSurface
        ) {
            var labelText by remember(inspectedBinding.id) { mutableStateOf(inspectedBinding.labelOverride) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${inspectedBinding.type.label} Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrecisionAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = inspectedBinding.type.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            onDeleteBinding(inspectedBinding.id)
                            inspectedBindingId = null
                        },
                        modifier = Modifier.testTag("inspector_delete_binding")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete key binding",
                            tint = HardwareCrimson
                        )
                    }
                }

                // Hardware key capture button
                Button(
                    onClick = {
                        awaitingHardwareKey = true
                        onArmKeyCapture { keyCode, keyLabel ->
                            awaitingHardwareKey = false
                            onUpdateBinding(
                                inspectedBinding.copy(primaryKeyCode = keyCode, keyLabel = keyLabel)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("inspector_capture_key_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (awaitingHardwareKey) SignalEmerald else PrecisionAmberContainer,
                        contentColor = if (awaitingHardwareKey) Color.Black else PrecisionAmber
                    )
                ) {
                    Text(
                        text = if (awaitingHardwareKey) {
                            "PRESS ANY LAPTOP / SCRCPY KEY NOW..."
                        } else {
                            "CURRENT KEY: [${inspectedBinding.keyLabel}] — TAP TO REBIND"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Quick Keycap Palette
                Text(
                    text = "OR PICK KEY / MOUSE BUTTON",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KeyCodeCatalog.quickPalette.take(24).forEach { opt ->
                        KeycapBadge(
                            text = opt.label,
                            highlighted = inspectedBinding.primaryKeyCode == opt.code,
                            onClick = {
                                awaitingHardwareKey = false
                                onCancelKeyCapture()
                                onUpdateBinding(
                                    inspectedBinding.copy(
                                        primaryKeyCode = opt.code,
                                        keyLabel = opt.label
                                    )
                                )
                            }
                        )
                    }
                }

                // Size Slider
                MachinedSliderRow(
                    label = "Control Radius / Size",
                    valueText = "${(inspectedBinding.radiusRatio * 100).roundToInt()}%",
                    value = inspectedBinding.radiusRatio,
                    valueRange = 0.035f..0.20f,
                    onValueChange = { r ->
                        onUpdateBinding(inspectedBinding.copy(radiusRatio = r))
                    }
                )

                // Turbo CPS Slider (for TURBO_FIRE)
                if (inspectedBinding.type == WidgetType.TURBO_FIRE) {
                    MachinedSliderRow(
                        label = "Rapid-Fire Frequency",
                        valueText = "${inspectedBinding.turboCps} CPS",
                        value = inspectedBinding.turboCps.toFloat(),
                        valueRange = 4f..30f,
                        onValueChange = { cps ->
                            onUpdateBinding(inspectedBinding.copy(turboCps = cps.roundToInt()))
                        },
                        accentColor = HardwareCrimson
                    )
                }

                // Macro Linker (for MACRO_TRIGGER)
                if (inspectedBinding.type == WidgetType.MACRO_TRIGGER && state.macros.isNotEmpty()) {
                    Text(
                        text = "ASSIGNED COMBO MACRO",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.macros, key = { it.id }) { macro ->
                            FilterChip(
                                selected = inspectedBinding.macroId == macro.id,
                                onClick = { onUpdateBinding(inspectedBinding.copy(macroId = macro.id)) },
                                label = { Text(macro.name) }
                            )
                        }
                    }
                }

                // Custom Label Input
                OutlinedTextField(
                    value = labelText,
                    onValueChange = {
                        labelText = it.take(10)
                        onUpdateBinding(inspectedBinding.copy(labelOverride = labelText))
                    },
                    label = { Text("Badge Sub-Label (e.g. FIRE, JUMP, ULT)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { inspectedBindingId = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Done", color = PrecisionAmber)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
