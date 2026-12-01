package com.example.engine

import android.view.KeyEvent
import com.example.data.model.ActiveTouchPoint
import com.example.data.model.EngineTelemetry
import com.example.data.model.InputPacketLog
import com.example.data.model.InputSourceType
import com.example.data.model.KeyBinding
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroActionType
import com.example.data.model.MacroSequence
import com.example.data.model.OverlayControlState
import com.example.data.model.SteeringCurveType
import com.example.data.model.WidgetType
import com.example.data.repository.KeymapperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

interface TouchGestureDispatcher {
    fun dispatchTap(xRatio: Float, yRatio: Float, durationMs: Long = 35L)
    fun dispatchSwipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 75L)
    fun dispatchDragSegment(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 45L)
    fun syncActivePointers(points: List<ActiveTouchPoint>)
    fun releaseAllPointers()
}

class KeymapRuntimeEngine(
    private val repository: KeymapperRepository
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _telemetry = MutableStateFlow(EngineTelemetry())
    val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

    private val _overlayState = MutableStateFlow(OverlayControlState())
    val overlayState: StateFlow<OverlayControlState> = _overlayState.asStateFlow()

    @Volatile
    private var gestureDispatcher: TouchGestureDispatcher? = null

    private val pressedKeys = ConcurrentHashMap.newKeySet<Int>()
    private val activeTouches = ConcurrentHashMap<Int, ActiveTouchPoint>()
    private val turboJobs = ConcurrentHashMap<Long, Job>()
    private val macroJobs = ConcurrentHashMap<Long, Job>()
    private var steeringJob: Job? = null
    private var recoilJob: Job? = null
    private var compositorJob: Job? = null

    // FPS Mouse-look virtual finger position (normalized)
    @Volatile private var aimFingerX = 0.64f
    @Volatile private var aimFingerY = 0.44f
    @Volatile private var aimFingerActive = false

    // Racing analog steering state (-1f..+1f)
    @Volatile private var currentSteerRaw = 0f
    @Volatile private var lastSteerTickNs = 0L

    // Telemetry metrics
    private val logCounter = AtomicLong(0L)
    private val packetTimestamps = ArrayDeque<Long>(256)
    private val recentLatencySamples = ArrayDeque<Float>(24)

    // Key capture callback for rebinding in UI or Overlay
    @Volatile
    var onCaptureNextKey: ((Int, String) -> Unit)? = null

    init {
        engineScope.launch {
            repository.ensureSeeded()
            combine(
                repository.profiles,
                repository.allBindings,
                repository.macros
            ) { profiles, allBindings, macros ->
                val active = profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull()
                val activeBindings = if (active != null) {
                    allBindings.filter { it.profileId == active.id }
                } else {
                    emptyList()
                }
                Triple(active, activeBindings, Pair(profiles, macros))
            }.collectLatest { (active, activeBindings, pair) ->
                val (profiles, macros) = pair
                _overlayState.update { state ->
                    state.copy(
                        activeProfile = active,
                        bindings = activeBindings,
                        allProfiles = profiles,
                        macros = macros,
                        hudOpacity = active?.hudOpacity ?: state.hudOpacity,
                        showKeyBadges = active?.showKeyLabels ?: state.showKeyBadges
                    )
                }
                active?.let { p ->
                    val aimBinding = activeBindings.firstOrNull { it.type == WidgetType.FPS_AIM_ANCHOR }
                    if (aimBinding != null && !aimFingerActive) {
                        aimFingerX = aimBinding.xRatio
                        aimFingerY = aimBinding.yRatio
                    }
                }
            }
        }
    }

    fun registerGestureDispatcher(dispatcher: TouchGestureDispatcher?) {
        gestureDispatcher = dispatcher
        _telemetry.update { it.copy(accessibilityConnected = dispatcher != null) }
    }

    fun setOverlayRunning(running: Boolean) {
        _telemetry.update { it.copy(overlayRunning = running) }
        _overlayState.update {
            it.copy(
                isOverlayActive = running,
                isEditMode = if (!running) false else it.isEditMode,
                isMenuExpanded = if (!running) false else it.isMenuExpanded
            )
        }
    }

    fun setEditMode(enabled: Boolean) {
        if (enabled) panicReleaseAll()
        _overlayState.update { it.copy(isEditMode = enabled) }
    }

    fun toggleShowKeys(): Boolean {
        val next = !_overlayState.value.showKeyBadges
        _overlayState.update { it.copy(showKeyBadges = next) }
        val active = _overlayState.value.activeProfile
        if (active != null) {
            engineScope.launch {
                repository.updateProfile(active.copy(showKeyLabels = next))
            }
        }
        return next
    }

    fun setShowKeys(show: Boolean) {
        _overlayState.update { it.copy(showKeyBadges = show) }
        val active = _overlayState.value.activeProfile
        if (active != null) {
            engineScope.launch {
                repository.updateProfile(active.copy(showKeyLabels = show))
            }
        }
    }

    fun setHudOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0f, 1f)
        _overlayState.update { it.copy(hudOpacity = clamped) }
        val active = _overlayState.value.activeProfile
        if (active != null) {
            engineScope.launch {
                repository.updateProfile(active.copy(hudOpacity = clamped))
            }
        }
    }

    fun setMenuExpanded(expanded: Boolean) {
        _overlayState.update { it.copy(isMenuExpanded = expanded) }
    }

    fun toggleRecoilStabilizer(): Boolean {
        val active = _overlayState.value.activeProfile ?: return false
        val next = !active.recoilEnabled
        val updated = active.copy(recoilEnabled = next)
        _overlayState.update { it.copy(activeProfile = updated) }
        engineScope.launch {
            repository.updateProfile(updated)
        }
        appendLog(
            _telemetry.value.activeSource.takeIf { it != InputSourceType.IDLE } ?: InputSourceType.SCRCPY_UHID,
            if (next) "Recoil Stabilizer ARMED (${(active.recoilStrength * 100).toInt()}%)" else "Recoil Stabilizer OFF"
        )
        return next
    }

    fun setUsbBridgeStatus(running: Boolean, clientConnected: Boolean, port: Int = 27189) {
        _telemetry.update {
            it.copy(
                usbBridgeRunning = running,
                usbBridgeClientConnected = clientConnected,
                usbBridgePort = port,
                activeSource = when {
                    clientConnected -> InputSourceType.USB_ADB_BRIDGE
                    !running && it.activeSource == InputSourceType.USB_ADB_BRIDGE -> InputSourceType.IDLE
                    else -> it.activeSource
                }
            )
        }
    }

    fun onForegroundPackageChanged(packageName: String) {
        if (packageName.isBlank()) return
        _telemetry.update { it.copy(activeForegroundPackage = packageName) }
        val matched = _overlayState.value.allProfiles.firstOrNull {
            it.targetPackageName.isNotBlank() && it.targetPackageName.equals(packageName, ignoreCase = true)
        }
        if (matched != null && matched.id != _overlayState.value.activeProfile?.id) {
            engineScope.launch {
                repository.setActiveProfile(matched.id)
                appendLog(InputSourceType.SCRCPY_UHID, "Auto-switched profile → ${matched.name}")
            }
        }
    }

    fun recordLatencySample(rttMs: Float, source: InputSourceType) {
        val clean = rttMs.coerceIn(0.1f, 250f)
        synchronized(recentLatencySamples) {
            if (recentLatencySamples.size >= 24) recentLatencySamples.removeFirst()
            recentLatencySamples.addLast(clean)
            val avg = recentLatencySamples.average().toFloat()
            val jitter = if (recentLatencySamples.size > 1) {
                recentLatencySamples.zipWithNext { a, b -> abs(a - b) }.average().toFloat()
            } else {
                0f
            }
            _telemetry.update {
                it.copy(
                    latencyMs = avg,
                    jitterMs = jitter,
                    activeSource = source
                )
            }
        }
    }

    fun toggleMouseLock(locked: Boolean? = null) {
        val next = locked ?: !_telemetry.value.mouseLocked
        _telemetry.update { it.copy(mouseLocked = next) }
        appendLog(
            _telemetry.value.activeSource.takeIf { it != InputSourceType.IDLE } ?: InputSourceType.USB_ADB_BRIDGE,
            if (next) "Mouse-Look LOCKED (FPS mode)" else "Mouse-Look UNLOCKED (Cursor mode)"
        )
    }

    /**
     * Primary entry point for ALL keyboard & mouse button events from:
     * - scrcpy UHID (`--keyboard=uhid`)
     * - scrcpy Virtual (`deviceId == -1`)
     * - USB ADB Socket Bridge
     * - In-App Touch Sandbox
     */
    fun handleKeyEvent(
        keyCode: Int,
        isDown: Boolean,
        source: InputSourceType,
        latencyMs: Float? = null
    ): Boolean {
        val captureCallback = onCaptureNextKey
        if (captureCallback != null && isDown) {
            onCaptureNextKey = null
            captureCallback(keyCode, KeyCodeCatalog.labelForKeyCode(keyCode))
            return true
        }

        // Global utility hotkeys (work anytime overlay is active)
        if (isDown && keyCode == KeyEvent.KEYCODE_F9) {
            val visible = toggleShowKeys()
            appendLog(source, if (visible) "HUD Keys SHOWN (F9)" else "HUD Keys HIDDEN — Ghost Mode (F9)")
            return true
        }
        if (isDown && keyCode == KeyEvent.KEYCODE_F10) {
            panicReleaseAll()
            appendLog(source, "PANIC: All virtual touches cleared (F10)")
            return true
        }
        if (isDown && keyCode == KeyEvent.KEYCODE_F8) {
            toggleMouseLock()
            return true
        }

        // Do not hijack keys while user is editing layout positions
        if (_overlayState.value.isEditMode) return false

        val state = _overlayState.value
        val profile = state.activeProfile ?: return false
        val bindings = state.bindings
        if (bindings.isEmpty()) return false

        recordPacketTick(source, latencyMs)

        if (isDown) {
            val wasAlreadyPressed = !pressedKeys.add(keyCode)
            if (wasAlreadyPressed) return isKeyBound(keyCode, bindings)
        } else {
            pressedKeys.remove(keyCode)
        }

        var consumed = false

        // 1. Check WASD Sticks (including Smart Sprint-Extend)
        bindings.filter { it.type == WidgetType.WASD_STICK }.forEach { stick ->
            if (keyCode == stick.secondaryKeyUp ||
                keyCode == stick.secondaryKeyDown ||
                keyCode == stick.secondaryKeyLeft ||
                keyCode == stick.secondaryKeyRight ||
                keyCode == stick.sprintKeyCode
            ) {
                consumed = true
                updateWasdStick(stick, profile)
            }
        }

        // 2. Check Racing Analog Steering
        bindings.filter { it.type == WidgetType.RACING_STEER }.forEach { steer ->
            if (keyCode == steer.secondaryKeyLeft || keyCode == steer.secondaryKeyRight) {
                consumed = true
                ensureSteeringLoop(steer, profile)
            }
        }

        // 3. Check MOBA Skill-Shot Cancel key (RMB by default)
        bindings.filter { it.type == WidgetType.MOBA_SKILL_SHOT }.forEach { skill ->
            if (keyCode == skill.cancelKeyCode && isDown && pressedKeys.contains(skill.primaryKeyCode)) {
                consumed = true
                cancelMobaSkillShot(skill)
            }
        }

        // 4. Direct primary-key bindings
        bindings.filter { it.primaryKeyCode == keyCode }.forEach { binding ->
            consumed = true
            when (binding.type) {
                WidgetType.TAP -> handleTapBinding(binding, isDown)
                WidgetType.HOLD -> handleHoldBinding(binding, isDown)
                WidgetType.TURBO_FIRE -> handleTurboBinding(binding, profile, isDown)
                WidgetType.MOBA_SKILL_SHOT -> handleMobaSkillShot(binding, profile, isDown)
                WidgetType.SWIPE_FLICK -> if (isDown) handleSwipeFlick(binding)
                WidgetType.MACRO_TRIGGER -> handleMacroTrigger(binding, state.macros, isDown)
                WidgetType.WASD_STICK, WidgetType.RACING_STEER, WidgetType.FPS_AIM_ANCHOR -> Unit
            }
        }

        if (consumed) {
            val keyName = KeyCodeCatalog.labelForKeyCode(keyCode)
            appendLog(source, "$keyName ${if (isDown) "DOWN" else "UP"}", latencyMs)
            publishTelemetryTouches(source)
        } else {
            _telemetry.update { it.copy(pressedKeyCodes = pressedKeys.toSet()) }
        }

        return consumed
    }

    /**
     * Handles raw relative mouse deltas from USB ADB Bridge or scrcpy UHID mouse.
     */
    fun handleMouseDelta(
        dx: Float,
        dy: Float,
        source: InputSourceType,
        latencyMs: Float? = null
    ) {
        if (_overlayState.value.isEditMode) return
        val state = _overlayState.value
        val profile = state.activeProfile ?: return

        recordPacketTick(source, latencyMs)

        // Update virtual cursor (used by MOBA Skill-Shot radial casting and Sandbox crosshair)
        val nextCursorX = (_telemetry.value.virtualCursorX + dx * 0.0018f).coerceIn(0.02f, 0.98f)
        val nextCursorY = (_telemetry.value.virtualCursorY + dy * 0.0018f).coerceIn(0.02f, 0.98f)
        _telemetry.update { it.copy(virtualCursorX = nextCursorX, virtualCursorY = nextCursorY) }

        // Check if any MOBA skill-shot is currently held → steer its radial cast drag!
        state.bindings.filter {
            it.type == WidgetType.MOBA_SKILL_SHOT && pressedKeys.contains(it.primaryKeyCode)
        }.forEach { skill ->
            updateMobaSkillShotVector(skill, profile, nextCursorX, nextCursorY)
        }

        // FPS Mouse-Look Anchor with Anti-Drift Auto-Recenter
        val aimAnchor = state.bindings.firstOrNull { it.type == WidgetType.FPS_AIM_ANCHOR } ?: return
        val scaleX = 0.00085f * profile.mouseSensitivityX * aimAnchor.sensitivityScale
        val scaleY = 0.00085f * profile.mouseSensitivityY * aimAnchor.sensitivityScale

        val prevX = aimFingerX
        val prevY = aimFingerY
        var targetX = prevX + dx * scaleX
        var targetY = prevY + dy * scaleY

        // Anti-Drift Auto-Recenter: if approaching screen edge, snap back to anchor cleanly
        val margin = 0.08f
        if (targetX < margin || targetX > 1f - margin || targetY < margin || targetY > 1f - margin) {
            aimFingerX = aimAnchor.xRatio
            aimFingerY = aimAnchor.yRatio
            targetX = (aimAnchor.xRatio + dx * scaleX).coerceIn(margin, 1f - margin)
            targetY = (aimAnchor.yRatio + dy * scaleY).coerceIn(margin, 1f - margin)
        }

        aimFingerActive = true
        gestureDispatcher?.dispatchDragSegment(prevX, prevY, targetX, targetY, durationMs = 24L)
        aimFingerX = targetX
        aimFingerY = targetY

        val pointerId = pointerIdFor(aimAnchor.id)
        activeTouches[pointerId] = ActiveTouchPoint(
            pointerId = pointerId,
            xRatio = targetX,
            yRatio = targetY,
            originXRatio = aimAnchor.xRatio,
            originYRatio = aimAnchor.yRatio,
            label = "AIM",
            type = WidgetType.FPS_AIM_ANCHOR
        )
        publishTelemetryTouches(source)
    }

    fun simulateMacro(macro: MacroSequence) {
        executeMacroSequence(macro, InputSourceType.SANDBOX_LOCAL)
    }

    fun panicReleaseAll() {
        pressedKeys.clear()
        activeTouches.clear()
        turboJobs.values.forEach { it.cancel() }
        turboJobs.clear()
        macroJobs.values.forEach { it.cancel() }
        macroJobs.clear()
        steeringJob?.cancel()
        steeringJob = null
        recoilJob?.cancel()
        recoilJob = null
        compositorJob?.cancel()
        compositorJob = null
        gestureDispatcher?.releaseAllPointers()
        currentSteerRaw = 0f
        aimFingerActive = false
        _telemetry.update {
            it.copy(
                pressedKeyCodes = emptySet(),
                activeTouches = emptyList(),
                steeringValue = 0f,
                sprintActive = false,
                recoilActive = false,
                activeMacroName = null
            )
        }
    }

    private fun isKeyBound(keyCode: Int, bindings: List<KeyBinding>): Boolean {
        return bindings.any { b ->
            b.primaryKeyCode == keyCode ||
                (b.type == WidgetType.WASD_STICK && (
                    keyCode == b.secondaryKeyUp ||
                        keyCode == b.secondaryKeyDown ||
                        keyCode == b.secondaryKeyLeft ||
                        keyCode == b.secondaryKeyRight ||
                        keyCode == b.sprintKeyCode
                    )) ||
                (b.type == WidgetType.RACING_STEER && (
                    keyCode == b.secondaryKeyLeft || keyCode == b.secondaryKeyRight
                    ))
        }
    }

    private fun handleTapBinding(binding: KeyBinding, isDown: Boolean) {
        val pid = pointerIdFor(binding.id)
        if (isDown) {
            activeTouches[pid] = ActiveTouchPoint(
                pointerId = pid,
                xRatio = binding.xRatio,
                yRatio = binding.yRatio,
                label = binding.labelOverride.ifBlank { binding.keyLabel },
                type = WidgetType.TAP
            )
            gestureDispatcher?.dispatchTap(binding.xRatio, binding.yRatio, durationMs = 36L)
        } else {
            activeTouches.remove(pid)
        }
    }

    private fun handleHoldBinding(binding: KeyBinding, isDown: Boolean) {
        val pid = pointerIdFor(binding.id)
        if (isDown) {
            activeTouches[pid] = ActiveTouchPoint(
                pointerId = pid,
                xRatio = binding.xRatio,
                yRatio = binding.yRatio,
                label = binding.labelOverride.ifBlank { binding.keyLabel },
                type = WidgetType.HOLD
            )
            gestureDispatcher?.dispatchTap(binding.xRatio, binding.yRatio, durationMs = 260L)
        } else {
            activeTouches.remove(pid)
        }
    }

    private fun handleTurboBinding(binding: KeyBinding, profile: KeymapProfile, isDown: Boolean) {
        val pid = pointerIdFor(binding.id)
        turboJobs.remove(binding.id)?.cancel()

        if (isDown) {
            val intervalMs = (1000L / binding.turboCps.coerceIn(4, 30)).coerceAtLeast(32L)
            if (profile.recoilEnabled) {
                startRecoilStabilizer(profile)
            }
            turboJobs[binding.id] = engineScope.launch {
                while (isActive && pressedKeys.contains(binding.primaryKeyCode)) {
                    activeTouches[pid] = ActiveTouchPoint(
                        pointerId = pid,
                        xRatio = binding.xRatio,
                        yRatio = binding.yRatio,
                        label = "${binding.turboCps}Hz",
                        type = WidgetType.TURBO_FIRE
                    )
                    gestureDispatcher?.dispatchTap(binding.xRatio, binding.yRatio, durationMs = 24L)
                    publishTelemetryTouches(_telemetry.value.activeSource)
                    delay(intervalMs / 2)
                    activeTouches.remove(pid)
                    publishTelemetryTouches(_telemetry.value.activeSource)
                    delay(intervalMs / 2)
                }
            }
        } else {
            activeTouches.remove(pid)
            stopRecoilStabilizer()
        }
    }

    private fun startRecoilStabilizer(profile: KeymapProfile) {
        recoilJob?.cancel()
        val aimAnchor = _overlayState.value.bindings.firstOrNull { it.type == WidgetType.FPS_AIM_ANCHOR } ?: return
        _telemetry.update { it.copy(recoilActive = true) }
        recoilJob = engineScope.launch {
            while (isActive) {
                val pullStep = 0.006f * profile.recoilStrength.coerceIn(0.05f, 1f)
                val fromY = aimFingerY
                val toY = (fromY + pullStep).coerceAtMost(0.90f)
                gestureDispatcher?.dispatchDragSegment(aimFingerX, fromY, aimFingerX, toY, durationMs = 30L)
                aimFingerY = if (toY >= 0.88f) aimAnchor.yRatio else toY
                activeTouches[pointerIdFor(aimAnchor.id)] = ActiveTouchPoint(
                    pointerId = pointerIdFor(aimAnchor.id),
                    xRatio = aimFingerX,
                    yRatio = aimFingerY,
                    originXRatio = aimAnchor.xRatio,
                    originYRatio = aimAnchor.yRatio,
                    label = "RECOIL",
                    type = WidgetType.FPS_AIM_ANCHOR
                )
                publishTelemetryTouches(_telemetry.value.activeSource)
                delay(38L)
            }
        }
    }

    private fun stopRecoilStabilizer() {
        recoilJob?.cancel()
        recoilJob = null
        _telemetry.update { it.copy(recoilActive = false) }
    }

    private fun updateWasdStick(stick: KeyBinding, profile: KeymapProfile) {
        var dx = 0f
        var dy = 0f
        if (pressedKeys.contains(stick.secondaryKeyUp)) dy -= 1f
        if (pressedKeys.contains(stick.secondaryKeyDown)) dy += 1f
        if (pressedKeys.contains(stick.secondaryKeyLeft)) dx -= 1f
        if (pressedKeys.contains(stick.secondaryKeyRight)) dx += 1f

        val sprintHeld = pressedKeys.contains(stick.sprintKeyCode)
        _telemetry.update { it.copy(sprintActive = sprintHeld && (dx != 0f || dy != 0f)) }

        val pid = pointerIdFor(stick.id)
        if (dx == 0f && dy == 0f) {
            activeTouches.remove(pid)
            return
        }

        val mag = hypot(dx, dy)
        val normX = dx / mag
        val normY = dy / mag
        val radius = stick.radiusRatio * if (sprintHeld) profile.sprintExtendFactor else 1.0f
        val targetX = (stick.xRatio + normX * radius).coerceIn(0.02f, 0.98f)
        val targetY = (stick.yRatio + normY * radius).coerceIn(0.02f, 0.98f)

        activeTouches[pid] = ActiveTouchPoint(
            pointerId = pid,
            xRatio = targetX,
            yRatio = targetY,
            originXRatio = stick.xRatio,
            originYRatio = stick.yRatio,
            label = if (sprintHeld) "SPRINT" else "WASD",
            type = WidgetType.WASD_STICK,
            intensity = if (sprintHeld) 1.3f else 1.0f
        )
        gestureDispatcher?.dispatchDragSegment(stick.xRatio, stick.yRatio, targetX, targetY, durationMs = 60L)
    }

    private fun handleMobaSkillShot(binding: KeyBinding, profile: KeymapProfile, isDown: Boolean) {
        val pid = pointerIdFor(binding.id)
        if (isDown) {
            updateMobaSkillShotVector(
                binding,
                profile,
                _telemetry.value.virtualCursorX,
                _telemetry.value.virtualCursorY
            )
        } else {
            val current = activeTouches.remove(pid)
            if (current != null) {
                gestureDispatcher?.dispatchSwipe(
                    binding.xRatio,
                    binding.yRatio,
                    current.xRatio,
                    current.yRatio,
                    durationMs = 45L
                )
            }
        }
    }

    private fun updateMobaSkillShotVector(
        binding: KeyBinding,
        profile: KeymapProfile,
        cursorX: Float,
        cursorY: Float
    ) {
        val angle = atan2((cursorY - 0.5f).toDouble(), (cursorX - 0.5f).toDouble())
        val castR = profile.mobaCastRadius.coerceIn(0.06f, 0.25f)
        val targetX = (binding.xRatio + cos(angle).toFloat() * castR).coerceIn(0.03f, 0.97f)
        val targetY = (binding.yRatio + sin(angle).toFloat() * castR).coerceIn(0.03f, 0.97f)
        val pid = pointerIdFor(binding.id)
        activeTouches[pid] = ActiveTouchPoint(
            pointerId = pid,
            xRatio = targetX,
            yRatio = targetY,
            originXRatio = binding.xRatio,
            originYRatio = binding.yRatio,
            label = binding.labelOverride.ifBlank { binding.keyLabel },
            type = WidgetType.MOBA_SKILL_SHOT
        )
    }

    private fun cancelMobaSkillShot(binding: KeyBinding) {
        val pid = pointerIdFor(binding.id)
        activeTouches[pid] = ActiveTouchPoint(
            pointerId = pid,
            xRatio = binding.endXRatio,
            yRatio = binding.endYRatio,
            originXRatio = binding.xRatio,
            originYRatio = binding.yRatio,
            label = "CANCEL",
            type = WidgetType.MOBA_SKILL_SHOT
        )
        gestureDispatcher?.dispatchSwipe(binding.xRatio, binding.yRatio, binding.endXRatio, binding.endYRatio, durationMs = 40L)
        engineScope.launch {
            delay(80L)
            activeTouches.remove(pid)
            publishTelemetryTouches(_telemetry.value.activeSource)
        }
    }

    private fun handleSwipeFlick(binding: KeyBinding) {
        val pid = pointerIdFor(binding.id)
        activeTouches[pid] = ActiveTouchPoint(
            pointerId = pid,
            xRatio = binding.endXRatio,
            yRatio = binding.endYRatio,
            originXRatio = binding.xRatio,
            originYRatio = binding.yRatio,
            label = binding.labelOverride.ifBlank { "SWIPE" },
            type = WidgetType.SWIPE_FLICK
        )
        gestureDispatcher?.dispatchSwipe(
            binding.xRatio,
            binding.yRatio,
            binding.endXRatio,
            binding.endYRatio,
            durationMs = 55L
        )
        engineScope.launch {
            delay(95L)
            activeTouches.remove(pid)
            publishTelemetryTouches(_telemetry.value.activeSource)
        }
    }

    private fun ensureSteeringLoop(steer: KeyBinding, profile: KeymapProfile) {
        if (steeringJob?.isActive == true) return
        lastSteerTickNs = System.nanoTime()
        steeringJob = engineScope.launch {
            val pid = pointerIdFor(steer.id)
            while (isActive) {
                val now = System.nanoTime()
                val dtMs = ((now - lastSteerTickNs) / 1_000_000f).coerceIn(4f, 40f)
                lastSteerTickNs = now

                val left = pressedKeys.contains(steer.secondaryKeyLeft)
                val right = pressedKeys.contains(steer.secondaryKeyRight)
                val targetDir = when {
                    left && !right -> -1f
                    right && !left -> 1f
                    else -> 0f
                }

                val rampStep = dtMs / profile.racingRampMs.coerceIn(60, 600).toFloat()
                val returnStep = rampStep * profile.racingReturnSpeed.coerceIn(0.6f, 4f)

                currentSteerRaw = when {
                    targetDir != 0f -> (currentSteerRaw + targetDir * rampStep).coerceIn(-1f, 1f)
                    abs(currentSteerRaw) <= returnStep -> 0f
                    else -> currentSteerRaw - sign(currentSteerRaw) * returnStep
                }

                val curved = applySteeringCurve(currentSteerRaw, profile.racingCurveType)
                _telemetry.update { it.copy(steeringValue = curved) }

                if (abs(curved) > 0.01f) {
                    val tx = (steer.xRatio + curved * steer.radiusRatio).coerceIn(0.03f, 0.97f)
                    activeTouches[pid] = ActiveTouchPoint(
                        pointerId = pid,
                        xRatio = tx,
                        yRatio = steer.yRatio,
                        originXRatio = steer.xRatio,
                        originYRatio = steer.yRatio,
                        label = "STEER ${(curved * 100).toInt()}%",
                        type = WidgetType.RACING_STEER
                    )
                    gestureDispatcher?.dispatchDragSegment(steer.xRatio, steer.yRatio, tx, steer.yRatio, durationMs = 28L)
                    publishTelemetryTouches(_telemetry.value.activeSource)
                } else {
                    activeTouches.remove(pid)
                    publishTelemetryTouches(_telemetry.value.activeSource)
                    if (targetDir == 0f) break
                }
                delay(16L) // ~60-120Hz smooth analog curve update
            }
        }
    }

    private fun handleMacroTrigger(binding: KeyBinding, macros: List<MacroSequence>, isDown: Boolean) {
        val macro = macros.firstOrNull { it.id == binding.macroId }
            ?: macros.firstOrNull { it.triggerKeyCode == binding.primaryKeyCode }
            ?: return

        if (isDown) {
            executeMacroSequence(macro, _telemetry.value.activeSource)
        } else if (macro.loopWhileHeld) {
            macroJobs.remove(macro.id)?.cancel()
            _telemetry.update { it.copy(activeMacroName = null) }
        }
    }

    private fun executeMacroSequence(macro: MacroSequence, source: InputSourceType) {
        macroJobs.remove(macro.id)?.cancel()
        macroJobs[macro.id] = engineScope.launch {
            _telemetry.update { it.copy(activeMacroName = macro.name) }
            appendLog(source, "MACRO ▶ ${macro.name} (${macro.steps.size} steps)")
            val pid = 9000 + (macro.id % 500).toInt()
            try {
                do {
                    for (step in macro.steps.sortedBy { it.orderIndex }) {
                        if (!isActive) break
                        val jitter = if (macro.humanizeJitterMs > 0) {
                            Random.nextInt(-macro.humanizeJitterMs, macro.humanizeJitterMs + 1)
                        } else 0
                        val dur = (step.durationMs + jitter).coerceAtLeast(15).toLong()
                        val waitAfter = (step.delayAfterMs + jitter).coerceAtLeast(0).toLong()

                        when (step.actionType) {
                            MacroActionType.TAP, MacroActionType.HOLD -> {
                                activeTouches[pid] = ActiveTouchPoint(
                                    pointerId = pid,
                                    xRatio = step.startXRatio,
                                    yRatio = step.startYRatio,
                                    label = step.label,
                                    type = WidgetType.MACRO_TRIGGER
                                )
                                publishTelemetryTouches(source)
                                gestureDispatcher?.dispatchTap(step.startXRatio, step.startYRatio, dur)
                                delay(dur)
                                activeTouches.remove(pid)
                                publishTelemetryTouches(source)
                            }
                            MacroActionType.SWIPE -> {
                                activeTouches[pid] = ActiveTouchPoint(
                                    pointerId = pid,
                                    xRatio = step.endXRatio,
                                    yRatio = step.endYRatio,
                                    originXRatio = step.startXRatio,
                                    originYRatio = step.startYRatio,
                                    label = step.label,
                                    type = WidgetType.MACRO_TRIGGER
                                )
                                publishTelemetryTouches(source)
                                gestureDispatcher?.dispatchSwipe(
                                    step.startXRatio,
                                    step.startYRatio,
                                    step.endXRatio,
                                    step.endYRatio,
                                    dur
                                )
                                delay(dur)
                                activeTouches.remove(pid)
                                publishTelemetryTouches(source)
                            }
                            MacroActionType.WAIT -> {
                                delay(dur)
                            }
                        }
                        if (waitAfter > 0L) delay(waitAfter)
                    }
                } while (isActive && macro.loopWhileHeld && pressedKeys.contains(macro.triggerKeyCode))
            } finally {
                activeTouches.remove(pid)
                _telemetry.update { it.copy(activeMacroName = null) }
                publishTelemetryTouches(source)
            }
        }
    }

    private fun recordPacketTick(source: InputSourceType, latencyMs: Float?) {
        val now = System.currentTimeMillis()
        var hz: Int
        synchronized(packetTimestamps) {
            packetTimestamps.addLast(now)
            while (packetTimestamps.isNotEmpty() && now - packetTimestamps.first() > 1000L) {
                packetTimestamps.removeFirst()
            }
            hz = packetTimestamps.size
        }
        if (latencyMs != null) {
            recordLatencySample(latencyMs, source)
        }
        _telemetry.update {
            it.copy(
                activeSource = source,
                pollingHz = hz,
                packetsProcessed = it.packetsProcessed + 1L
            )
        }
    }

    private fun publishTelemetryTouches(source: InputSourceType) {
        val touches = activeTouches.values.toList()
        _telemetry.update {
            it.copy(
                activeSource = source,
                pressedKeyCodes = pressedKeys.toSet(),
                activeTouches = touches
            )
        }
        if (touches.isNotEmpty()) {
            ensureCompositorLoop()
        } else {
            gestureDispatcher?.syncActivePointers(emptyList())
        }
    }

    private fun ensureCompositorLoop() {
        if (compositorJob?.isActive == true) return
        compositorJob = engineScope.launch {
            while (isActive) {
                val snapshot = activeTouches.values.toList()
                gestureDispatcher?.syncActivePointers(snapshot)
                if (snapshot.isEmpty()) break
                delay(18L)
            }
        }
    }

    fun appendLog(source: InputSourceType, summary: String, latencyMs: Float? = null) {
        val entry = InputPacketLog(
            id = logCounter.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            source = source,
            summary = summary,
            latencyMs = latencyMs
        )
        _telemetry.update { state ->
            state.copy(recentLogs = (listOf(entry) + state.recentLogs).take(30))
        }
    }

    private fun pointerIdFor(bindingId: Long): Int = (bindingId % 10_000L).toInt() + 100

    companion object {
        fun applySteeringCurve(rawInput: Float, curveType: SteeringCurveType): Float {
            val mag = abs(rawInput).coerceIn(0f, 1f)
            val s = sign(rawInput)
            return when (curveType) {
                SteeringCurveType.LINEAR -> s * mag
                SteeringCurveType.PROGRESSIVE -> s * mag.pow(curveType.exponent)
                SteeringCurveType.PRECISION_S -> {
                    // Smooth S-curve: ultra-fine center precision + crisp apex lock
                    val curved = mag * mag * (3f - 2f * mag)
                    s * curved
                }
            }
        }
    }
}
