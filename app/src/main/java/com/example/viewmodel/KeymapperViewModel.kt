package com.example.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.hardware.input.InputManager
import android.provider.Settings
import android.text.TextUtils
import android.view.InputDevice
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KeymapperApp
import com.example.data.model.ConnectedInputDevice
import com.example.data.model.EngineTelemetry
import com.example.data.model.GameGenre
import com.example.data.model.InputSourceType
import com.example.data.model.KeyBinding
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroSequence
import com.example.data.model.OverlayControlState
import com.example.data.model.ScrcpyConfig
import com.example.data.model.WidgetType
import com.example.data.repository.AppPreferences
import com.example.engine.ScrcpyCommandGenerator
import com.example.service.FloatingOverlayService
import com.example.service.KeymapperAccessibilityService
import com.example.service.UsbBridgeService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SystemReadiness(
    val hasOverlayPermission: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val connectedDevices: List<ConnectedInputDevice> = emptyList()
)

data class KeymapperUiState(
    val profiles: List<KeymapProfile> = emptyList(),
    val activeProfile: KeymapProfile? = null,
    val activeBindings: List<KeyBinding> = emptyList(),
    val bindingCounts: Map<Long, Int> = emptyMap(),
    val macros: List<MacroSequence> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val telemetry: EngineTelemetry = EngineTelemetry(),
    val overlayState: OverlayControlState = OverlayControlState(),
    val readiness: SystemReadiness = SystemReadiness(),
    val snackbarMessage: String? = null
)

class KeymapperViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KeymapperApp
    private val repository = app.repository
    val runtimeEngine = app.runtimeEngine

    private val _readiness = MutableStateFlow(SystemReadiness())
    private val _snackbar = MutableStateFlow<String?>(null)

    private val dataBundle = combine(
        repository.profiles,
        repository.allBindings,
        repository.macros,
        repository.preferences
    ) { profiles, allBindings, macros, prefs ->
        val active = profiles.firstOrNull { it.isActive } ?: profiles.firstOrNull()
        val activeBindings = if (active != null) {
            allBindings.filter { it.profileId == active.id }
        } else {
            emptyList()
        }
        val counts = allBindings.groupingBy { it.profileId }.eachCount()
        DataBundle(profiles, active, activeBindings, counts, macros, prefs)
    }

    val uiState: StateFlow<KeymapperUiState> = combine(
        dataBundle,
        runtimeEngine.telemetry,
        runtimeEngine.overlayState,
        _readiness,
        _snackbar
    ) { bundle, telemetry, overlay, readiness, snackbar ->
        KeymapperUiState(
            profiles = bundle.profiles,
            activeProfile = bundle.activeProfile,
            activeBindings = bundle.activeBindings,
            bindingCounts = bundle.bindingCounts,
            macros = bundle.macros,
            preferences = bundle.preferences,
            telemetry = telemetry,
            overlayState = overlay,
            readiness = readiness,
            snackbarMessage = snackbar
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = KeymapperUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
        refreshSystemStatus()
    }

    fun refreshSystemStatus() {
        val ctx = getApplication<Application>()
        val overlayOk = Settings.canDrawOverlays(ctx)
        val a11yOk = isAccessibilityServiceEnabled(ctx) || runtimeEngine.telemetry.value.accessibilityConnected
        val devices = scanConnectedInputDevices(ctx)
        _readiness.update {
            SystemReadiness(
                hasOverlayPermission = overlayOk,
                isAccessibilityEnabled = a11yOk,
                connectedDevices = devices
            )
        }
    }

    fun toggleFloatingHud(): Boolean {
        val ctx = getApplication<Application>()
        if (runtimeEngine.telemetry.value.overlayRunning) {
            FloatingOverlayService.stop(ctx)
            showMessage("Floating HUD stopped")
            return true
        }
        if (!Settings.canDrawOverlays(ctx)) {
            showMessage("Grant 'Display over other apps' permission first")
            return false
        }
        FloatingOverlayService.start(ctx)
        showMessage("Floating HUD launched — tap the amber PK pill over any game")
        return true
    }

    fun toggleUsbBridge() {
        val ctx = getApplication<Application>()
        val port = uiState.value.preferences.scrcpyConfig.tcpBridgePort
        if (runtimeEngine.telemetry.value.usbBridgeRunning) {
            UsbBridgeService.stop(ctx)
            showMessage("USB ADB Bridge stopped")
        } else {
            UsbBridgeService.start(ctx, port)
            showMessage("USB ADB Bridge listening on 127.0.0.1:$port")
        }
    }

    fun sendBridgeLoopbackPing() {
        val ctx = getApplication<Application>()
        if (!runtimeEngine.telemetry.value.usbBridgeRunning) {
            showMessage("Start the USB Bridge server first to test loopback ping")
            return
        }
        UsbBridgeService.sendSelfPing(ctx)
    }

    fun toggleShowKeys() {
        val visible = runtimeEngine.toggleShowKeys()
        showMessage(if (visible) "In-game key badges visible" else "Ghost Mode ON — keys hidden")
    }

    fun setHudOpacity(opacity: Float) {
        runtimeEngine.setHudOpacity(opacity)
    }

    fun panicReleaseAll() {
        runtimeEngine.panicReleaseAll()
        showMessage("All virtual touches cleared")
    }

    fun activateProfile(profileId: Long) {
        viewModelScope.launch {
            repository.setActiveProfile(profileId)
            val name = uiState.value.profiles.firstOrNull { it.id == profileId }?.name ?: "Profile"
            showMessage("Activated $name")
        }
    }

    fun createProfile(name: String, genre: GameGenre, packageName: String) {
        viewModelScope.launch {
            repository.createProfile(name, genre, packageName)
            showMessage("Created ${name.ifBlank { genre.label }}")
        }
    }

    fun cloneProfile(profileId: Long) {
        viewModelScope.launch {
            repository.cloneProfile(profileId)
            showMessage("Profile cloned locally")
        }
    }

    fun deleteProfile(profileId: Long) {
        viewModelScope.launch {
            if (uiState.value.profiles.size <= 1) {
                showMessage("Keep at least one profile")
                return@launch
            }
            repository.deleteProfile(profileId)
            val fallback = uiState.value.profiles.firstOrNull { it.id != profileId }
            if (fallback != null && uiState.value.activeProfile?.id == profileId) {
                repository.setActiveProfile(fallback.id)
            }
            showMessage("Profile deleted")
        }
    }

    fun updateProfile(profile: KeymapProfile) {
        viewModelScope.launch {
            repository.updateProfile(profile)
        }
    }

    fun addWidgetToActiveProfile(type: WidgetType) {
        val profile = uiState.value.activeProfile ?: return
        val existingCount = uiState.value.activeBindings.size
        val offset = ((existingCount % 5) - 2) * 0.045f
        val defaultKey = when (type) {
            WidgetType.WASD_STICK -> KeyEvent.KEYCODE_W to "WASD"
            WidgetType.FPS_AIM_ANCHOR -> KeyCodeCatalog.MOUSE_MOVE_ANCHOR to "AIM"
            WidgetType.TURBO_FIRE -> KeyCodeCatalog.MOUSE_LEFT to "LMB"
            WidgetType.MOBA_SKILL_SHOT -> KeyEvent.KEYCODE_Q to "Q"
            WidgetType.RACING_STEER -> KeyEvent.KEYCODE_A to "A / D"
            WidgetType.MACRO_TRIGGER -> KeyEvent.KEYCODE_U to "U"
            WidgetType.SWIPE_FLICK -> KeyEvent.KEYCODE_G to "G"
            WidgetType.HOLD -> KeyCodeCatalog.MOUSE_RIGHT to "RMB"
            WidgetType.TAP -> KeyEvent.KEYCODE_F to "F"
        }
        val firstMacroId = if (type == WidgetType.MACRO_TRIGGER) uiState.value.macros.firstOrNull()?.id else null
        viewModelScope.launch {
            repository.addBinding(
                KeyBinding(
                    profileId = profile.id,
                    type = type,
                    primaryKeyCode = defaultKey.first,
                    keyLabel = defaultKey.second,
                    xRatio = (0.50f + offset).coerceIn(0.14f, 0.86f),
                    yRatio = (0.52f + offset).coerceIn(0.16f, 0.84f),
                    radiusRatio = if (type == WidgetType.WASD_STICK || type == WidgetType.RACING_STEER) 0.115f else 0.058f,
                    endXRatio = (0.64f + offset).coerceIn(0.14f, 0.88f),
                    endYRatio = (0.40f + offset).coerceIn(0.16f, 0.84f),
                    macroId = firstMacroId,
                    labelOverride = type.badgeCode
                )
            )
            showMessage("Added ${type.label}")
        }
    }

    fun updateBinding(binding: KeyBinding) {
        viewModelScope.launch {
            repository.updateBinding(binding)
        }
    }

    fun deleteBinding(bindingId: Long) {
        viewModelScope.launch {
            repository.deleteBinding(bindingId)
            showMessage("Key binding removed")
        }
    }

    fun saveMacro(macro: MacroSequence) {
        viewModelScope.launch {
            repository.saveMacro(macro)
            showMessage("Saved macro \"${macro.name}\"")
        }
    }

    fun deleteMacro(macroId: Long) {
        viewModelScope.launch {
            repository.deleteMacro(macroId)
            showMessage("Macro deleted")
        }
    }

    fun simulateMacro(macro: MacroSequence) {
        runtimeEngine.simulateMacro(macro)
        showMessage("Simulating ${macro.name} (${macro.steps.size} steps)")
    }

    fun updateScrcpyConfig(config: ScrcpyConfig) {
        viewModelScope.launch {
            repository.updateScrcpyConfig(config)
        }
    }

    fun updatePreferences(haptic: Boolean, autoSwitch: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences(haptic, autoSwitch)
        }
    }

    suspend fun exportActiveProfileJson(): String? {
        val activeId = uiState.value.activeProfile?.id ?: return null
        return runCatching { repository.exportProfileToJson(activeId) }.getOrNull()
    }

    fun importProfileJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                repository.importProfileFromJson(rawJson)
            }.onSuccess {
                showMessage("Imported profile & activated locally")
            }.onFailure {
                showMessage("Invalid profile JSON file")
            }
        }
    }

    fun buildPythonBridgeScript(): String =
        ScrcpyCommandGenerator.buildPythonBridgeScript(uiState.value.preferences.scrcpyConfig.tcpBridgePort)

    fun dispatchSandboxKey(keyCode: Int, isDown: Boolean): Boolean {
        return runtimeEngine.handleKeyEvent(
            keyCode = keyCode,
            isDown = isDown,
            source = InputSourceType.SANDBOX_LOCAL,
            latencyMs = 0.6f
        )
    }

    fun dispatchSandboxMouseDelta(dx: Float, dy: Float) {
        runtimeEngine.handleMouseDelta(
            dx = dx,
            dy = dy,
            source = InputSourceType.SANDBOX_LOCAL,
            latencyMs = 0.5f
        )
    }

    fun armKeyCapture(onCaptured: (Int, String) -> Unit) {
        runtimeEngine.onCaptureNextKey = onCaptured
    }

    fun cancelKeyCapture() {
        runtimeEngine.onCaptureNextKey = null
    }

    fun showMessage(message: String) {
        _snackbar.value = message
    }

    fun consumeSnackbar() {
        _snackbar.value = null
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, KeymapperAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component == expected) return true
        }
        return false
    }

    private fun scanConnectedInputDevices(context: Context): List<ConnectedInputDevice> {
        val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return emptyList()
        return im.inputDeviceIds.toList().mapNotNull { id ->
            val dev = im.getInputDevice(id) ?: return@mapNotNull null
            val sources = dev.sources
            val isKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            val isMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (!isKeyboard && !isMouse && !isGamepad) return@mapNotNull null
            val lower = dev.name.lowercase()
            ConnectedInputDevice(
                id = dev.id,
                name = dev.name.ifBlank { "Input Device #$id" },
                isVirtual = dev.isVirtual,
                isUhidLikely = lower.contains("uhid") || lower.contains("scrcpy") || lower.contains("aoa"),
                supportsKeyboard = isKeyboard,
                supportsMouse = isMouse,
                supportsGamepad = isGamepad,
                vendorId = dev.vendorId,
                productId = dev.productId
            )
        }
    }

    private data class DataBundle(
        val profiles: List<KeymapProfile>,
        val activeProfile: KeymapProfile?,
        val activeBindings: List<KeyBinding>,
        val bindingCounts: Map<Long, Int>,
        val macros: List<MacroSequence>,
        val preferences: AppPreferences
    )
}
