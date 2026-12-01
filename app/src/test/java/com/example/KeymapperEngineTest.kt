package com.example

import com.example.data.model.KeyCodeCatalog
import com.example.data.model.ScrcpyConfig
import com.example.data.model.SteeringCurveType
import com.example.engine.KeymapRuntimeEngine
import com.example.engine.ScrcpyCommandGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeymapperEngineTest {

    @Test
    fun `steering curve outputs smooth monotonic analog values`() {
        val linear = KeymapRuntimeEngine.applySteeringCurve(0.5f, SteeringCurveType.LINEAR)
        val prog = KeymapRuntimeEngine.applySteeringCurve(0.5f, SteeringCurveType.PROGRESSIVE)
        val sCurve = KeymapRuntimeEngine.applySteeringCurve(0.5f, SteeringCurveType.PRECISION_S)
        val neg = KeymapRuntimeEngine.applySteeringCurve(-0.8f, SteeringCurveType.PROGRESSIVE)

        assertEquals(0.5f, linear, 0.001f)
        assertTrue("Progressive curve should soften mid-steer", prog < linear && prog > 0f)
        assertEquals(0.5f, sCurve, 0.001f)
        assertTrue("Negative steer input preserves negative direction", neg < 0f)
        assertEquals(1.0f, KeymapRuntimeEngine.applySteeringCurve(1.5f, SteeringCurveType.LINEAR), 0.001f)
    }

    @Test
    fun `scrcpy command generator includes UHID flags and one-click ADB forward`() {
        val cfg = ScrcpyConfig(
            uhidKeyboard = true,
            uhidMouse = true,
            maxFps = 120,
            videoBitrateMbps = 16,
            turnScreenOff = true,
            tcpBridgePort = 27189
        )
        val cmd = ScrcpyCommandGenerator.buildScrcpyCommand(cfg)
        val combo = ScrcpyCommandGenerator.buildOneClickLauncherCommand(cfg)
        val script = ScrcpyCommandGenerator.buildPythonBridgeScript(27189)

        assertTrue(cmd.contains("--keyboard=uhid"))
        assertTrue(cmd.contains("--mouse=uhid"))
        assertTrue(cmd.contains("--max-fps=120"))
        assertTrue(cmd.contains("--turn-screen-off"))
        assertTrue(combo.startsWith("adb forward tcp:27189 tcp:27189 && scrcpy"))
        assertTrue(script.contains("PORT = 27189"))
        assertTrue(script.contains("mouse_locked"))
    }

    @Test
    fun `key code catalog maps custom mouse buttons accurately`() {
        assertEquals("LMB", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_LEFT))
        assertEquals("RMB", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_RIGHT))
        assertEquals("MMB", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_MIDDLE))
        assertEquals("MW+", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_WHEEL_UP))
        assertEquals("MW-", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_WHEEL_DOWN))
        assertEquals("AIM", KeyCodeCatalog.labelForKeyCode(KeyCodeCatalog.MOUSE_MOVE_ANCHOR))
    }
}
