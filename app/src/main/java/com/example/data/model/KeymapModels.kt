package com.example.data.model

import android.view.KeyEvent

enum class GameGenre(val label: String, val shortTag: String) {
    FPS("FPS & Battle Royale", "FPS"),
    MOBA("MOBA & Action RPG", "MOBA"),
    FIGHTING("Fighting & Platformer", "FIGHT"),
    RACING("Racing & Driving", "RACE"),
    CUSTOM("Custom Universal", "CUSTOM")
}

enum class WidgetType(val label: String, val badgeCode: String, val description: String) {
    TAP("Tap Key", "TAP", "Instant touch press & release"),
    HOLD("Hold Key", "HOLD", "Continuous touch while held"),
    WASD_STICK("WASD Stick", "WASD", "8-way movement + Shift sprint extend"),
    FPS_AIM_ANCHOR("FPS Mouse Look", "AIM", "Raw mouse look + auto-recenter + recoil"),
    TURBO_FIRE("Turbo Rapid-Fire", "TURBO", "High-frequency tap burst (5-30 CPS)"),
    MOBA_SKILL_SHOT("MOBA Skill-Shot", "CAST", "Cursor-aimed radial cast + RMB cancel"),
    RACING_STEER("Racing Analog Steer", "STEER", "Progressive analog curve for A/D keys"),
    SWIPE_FLICK("Swipe / Flick", "SWIPE", "Directional dodge or camera flick"),
    MACRO_TRIGGER("Combo Macro", "MACRO", "Triggers a timed multi-step sequence")
}

enum class MacroActionType(val label: String) {
    TAP("Tap"),
    HOLD("Hold"),
    SWIPE("Swipe"),
    WAIT("Wait Delay")
}

enum class SteeringCurveType(val label: String, val exponent: Float) {
    LINEAR("Linear (1:1)", 1.0f),
    PROGRESSIVE("Progressive (1.65x)", 1.65f),
    PRECISION_S("Precision S-Curve", 2.15f)
}

enum class InputSourceType(val label: String) {
    IDLE("STANDBY"),
    SCRCPY_UHID("SCRCPY UHID"),
    SCRCPY_VIRTUAL("SCRCPY VIRTUAL"),
    USB_ADB_BRIDGE("USB ADB BRIDGE"),
    HARDWARE_USB("PHYSICAL USB/BT"),
    SANDBOX_LOCAL("TOUCH SANDBOX")
}

data class KeymapProfile(
    val id: Long = 0L,
    val name: String,
    val genre: GameGenre,
    val targetPackageName: String = "",
    val isActive: Boolean = false,
    val hudOpacity: Float = 0.78f,
    val showKeyLabels: Boolean = true,
    val mouseSensitivityX: Float = 1.35f,
    val mouseSensitivityY: Float = 1.15f,
    val recoilEnabled: Boolean = false,
    val recoilStrength: Float = 0.28f,
    val racingCurveType: SteeringCurveType = SteeringCurveType.PROGRESSIVE,
    val racingRampMs: Int = 210,
    val racingReturnSpeed: Float = 1.6f,
    val sprintExtendFactor: Float = 1.45f,
    val mobaCastRadius: Float = 0.14f,
    val updatedAt: Long = System.currentTimeMillis()
)

data class KeyBinding(
    val id: Long = 0L,
    val profileId: Long,
    val type: WidgetType,
    val primaryKeyCode: Int,
    val keyLabel: String,
    val secondaryKeyUp: Int = KeyEvent.KEYCODE_W,
    val secondaryKeyDown: Int = KeyEvent.KEYCODE_S,
    val secondaryKeyLeft: Int = KeyEvent.KEYCODE_A,
    val secondaryKeyRight: Int = KeyEvent.KEYCODE_D,
    val sprintKeyCode: Int = KeyEvent.KEYCODE_SHIFT_LEFT,
    val cancelKeyCode: Int = KeyCodeCatalog.MOUSE_RIGHT,
    val xRatio: Float,
    val yRatio: Float,
    val radiusRatio: Float = 0.065f,
    val endXRatio: Float = 0.5f,
    val endYRatio: Float = 0.5f,
    val turboCps: Int = 14,
    val macroId: Long? = null,
    val sensitivityScale: Float = 1.0f,
    val labelOverride: String = ""
)

data class MacroSequence(
    val id: Long = 0L,
    val name: String,
    val genre: GameGenre = GameGenre.FIGHTING,
    val triggerKeyCode: Int = KeyEvent.KEYCODE_U,
    val triggerKeyLabel: String = "U",
    val loopWhileHeld: Boolean = false,
    val humanizeJitterMs: Int = 4,
    val steps: List<MacroStep> = emptyList()
)

data class MacroStep(
    val id: Long = 0L,
    val macroId: Long = 0L,
    val orderIndex: Int = 0,
    val actionType: MacroActionType = MacroActionType.TAP,
    val label: String = "Strike",
    val startXRatio: Float = 0.78f,
    val startYRatio: Float = 0.68f,
    val endXRatio: Float = 0.85f,
    val endYRatio: Float = 0.52f,
    val durationMs: Int = 45,
    val delayAfterMs: Int = 35
)

data class ActiveTouchPoint(
    val pointerId: Int,
    val xRatio: Float,
    val yRatio: Float,
    val originXRatio: Float = xRatio,
    val originYRatio: Float = yRatio,
    val label: String,
    val type: WidgetType,
    val intensity: Float = 1f
)

data class InputPacketLog(
    val id: Long,
    val timestampMs: Long,
    val source: InputSourceType,
    val summary: String,
    val latencyMs: Float? = null
)

data class ConnectedInputDevice(
    val id: Int,
    val name: String,
    val isVirtual: Boolean,
    val isUhidLikely: Boolean,
    val supportsKeyboard: Boolean,
    val supportsMouse: Boolean,
    val supportsGamepad: Boolean,
    val vendorId: Int,
    val productId: Int
)

data class ScrcpyConfig(
    val uhidKeyboard: Boolean = true,
    val uhidMouse: Boolean = true,
    val uhidGamepad: Boolean = false,
    val maxFps: Int = 120,
    val videoBitrateMbps: Int = 16,
    val turnScreenOff: Boolean = false,
    val stayAwake: Boolean = true,
    val noAudio: Boolean = false,
    val fullscreen: Boolean = false,
    val tcpBridgePort: Int = 27189
)

data class EngineTelemetry(
    val accessibilityConnected: Boolean = false,
    val overlayRunning: Boolean = false,
    val usbBridgeRunning: Boolean = false,
    val usbBridgeClientConnected: Boolean = false,
    val usbBridgePort: Int = 27189,
    val activeSource: InputSourceType = InputSourceType.IDLE,
    val latencyMs: Float = 0f,
    val jitterMs: Float = 0f,
    val pollingHz: Int = 0,
    val packetsProcessed: Long = 0L,
    val mouseLocked: Boolean = false,
    val steeringValue: Float = 0f,
    val sprintActive: Boolean = false,
    val recoilActive: Boolean = false,
    val activeMacroName: String? = null,
    val activeForegroundPackage: String = "",
    val pressedKeyCodes: Set<Int> = emptySet(),
    val activeTouches: List<ActiveTouchPoint> = emptyList(),
    val recentLogs: List<InputPacketLog> = emptyList(),
    val virtualCursorX: Float = 0.5f,
    val virtualCursorY: Float = 0.5f
)

data class OverlayControlState(
    val isOverlayActive: Boolean = false,
    val isEditMode: Boolean = false,
    val showKeyBadges: Boolean = true,
    val hudOpacity: Float = 0.78f,
    val isMenuExpanded: Boolean = false,
    val activeProfile: KeymapProfile? = null,
    val bindings: List<KeyBinding> = emptyList(),
    val allProfiles: List<KeymapProfile> = emptyList(),
    val macros: List<MacroSequence> = emptyList()
)

object KeyCodeCatalog {
    const val MOUSE_LEFT = -101
    const val MOUSE_RIGHT = -102
    const val MOUSE_MIDDLE = -103
    const val MOUSE_WHEEL_UP = -104
    const val MOUSE_WHEEL_DOWN = -105
    const val MOUSE_MOVE_ANCHOR = -110

    data class KeyOption(val code: Int, val label: String, val category: String)

    val quickPalette: List<KeyOption> = listOf(
        KeyOption(MOUSE_LEFT, "LMB", "Mouse"),
        KeyOption(MOUSE_RIGHT, "RMB", "Mouse"),
        KeyOption(MOUSE_MIDDLE, "MMB", "Mouse"),
        KeyOption(MOUSE_WHEEL_UP, "MW+", "Mouse"),
        KeyOption(MOUSE_WHEEL_DOWN, "MW-", "Mouse"),
        KeyOption(KeyEvent.KEYCODE_SPACE, "SPACE", "Core"),
        KeyOption(KeyEvent.KEYCODE_SHIFT_LEFT, "SHIFT", "Core"),
        KeyOption(KeyEvent.KEYCODE_CTRL_LEFT, "CTRL", "Core"),
        KeyOption(KeyEvent.KEYCODE_ALT_LEFT, "ALT", "Core"),
        KeyOption(KeyEvent.KEYCODE_TAB, "TAB", "Core"),
        KeyOption(KeyEvent.KEYCODE_Q, "Q", "Letters"),
        KeyOption(KeyEvent.KEYCODE_W, "W", "Letters"),
        KeyOption(KeyEvent.KEYCODE_E, "E", "Letters"),
        KeyOption(KeyEvent.KEYCODE_R, "R", "Letters"),
        KeyOption(KeyEvent.KEYCODE_T, "T", "Letters"),
        KeyOption(KeyEvent.KEYCODE_F, "F", "Letters"),
        KeyOption(KeyEvent.KEYCODE_G, "G", "Letters"),
        KeyOption(KeyEvent.KEYCODE_C, "C", "Letters"),
        KeyOption(KeyEvent.KEYCODE_V, "V", "Letters"),
        KeyOption(KeyEvent.KEYCODE_X, "X", "Letters"),
        KeyOption(KeyEvent.KEYCODE_Z, "Z", "Letters"),
        KeyOption(KeyEvent.KEYCODE_B, "B", "Letters"),
        KeyOption(KeyEvent.KEYCODE_D, "D", "Letters"),
        KeyOption(KeyEvent.KEYCODE_U, "U", "Letters"),
        KeyOption(KeyEvent.KEYCODE_I, "I", "Letters"),
        KeyOption(KeyEvent.KEYCODE_J, "J", "Letters"),
        KeyOption(KeyEvent.KEYCODE_K, "K", "Letters"),
        KeyOption(KeyEvent.KEYCODE_L, "L", "Letters"),
        KeyOption(KeyEvent.KEYCODE_O, "O", "Letters"),
        KeyOption(KeyEvent.KEYCODE_1, "1", "Numbers"),
        KeyOption(KeyEvent.KEYCODE_2, "2", "Numbers"),
        KeyOption(KeyEvent.KEYCODE_3, "3", "Numbers"),
        KeyOption(KeyEvent.KEYCODE_4, "4", "Numbers"),
        KeyOption(KeyEvent.KEYCODE_5, "5", "Numbers"),
        KeyOption(KeyEvent.KEYCODE_F1, "F1", "Fn"),
        KeyOption(KeyEvent.KEYCODE_F2, "F2", "Fn"),
        KeyOption(KeyEvent.KEYCODE_F9, "F9", "Fn")
    )

    fun labelForKeyCode(keyCode: Int): String = when (keyCode) {
        MOUSE_LEFT -> "LMB"
        MOUSE_RIGHT -> "RMB"
        MOUSE_MIDDLE -> "MMB"
        MOUSE_WHEEL_UP -> "MW+"
        MOUSE_WHEEL_DOWN -> "MW-"
        MOUSE_MOVE_ANCHOR -> "AIM"
        KeyEvent.KEYCODE_SPACE -> "SPACE"
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> "SHIFT"
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> "CTRL"
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> "ALT"
        KeyEvent.KEYCODE_TAB -> "TAB"
        KeyEvent.KEYCODE_ENTER -> "ENTER"
        KeyEvent.KEYCODE_ESCAPE -> "ESC"
        KeyEvent.KEYCODE_GRAVE -> "`"
        else -> {
            val raw = KeyEvent.keyCodeToString(keyCode)
            raw.removePrefix("KEYCODE_").take(6)
        }
    }
}
