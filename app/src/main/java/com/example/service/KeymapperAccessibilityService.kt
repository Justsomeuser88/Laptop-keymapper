package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.InputDevice
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.KeymapperApp
import com.example.data.model.ActiveTouchPoint
import com.example.data.model.InputSourceType
import com.example.engine.TouchGestureDispatcher

class KeymapperAccessibilityService : AccessibilityService(), TouchGestureDispatcher {

    private val engine by lazy { (application as KeymapperApp).runtimeEngine }

    override fun onServiceConnected() {
        super.onServiceConnected()
        engine.registerGestureDispatcher(this)
        engine.appendLog(InputSourceType.SCRCPY_UHID, "Accessibility Touch Engine CONNECTED")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != packageName) {
                engine.onForegroundPackageChanged(pkg)
            }
        }
    }

    override fun onInterrupt() {
        engine.panicReleaseAll()
    }

    override fun onDestroy() {
        engine.panicReleaseAll()
        engine.registerGestureDispatcher(null)
        super.onDestroy()
    }

    /**
     * Intentionally accepts BOTH physical/UHID keyboard devices AND virtual scrcpy events
     * (deviceId == -1 / KeyCharacterMap.VIRTUAL_KEYBOARD) so scrcpy works with or without --keyboard=uhid.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val action = event.action
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) {
            return super.onKeyEvent(event)
        }
        // Ignore auto-repeat down events to keep latency clean and avoid duplicate taps
        if (action == KeyEvent.ACTION_DOWN && event.repeatCount > 0) {
            return engine.overlayState.value.isOverlayActive
        }

        val source = classifyInputSource(event)
        val isDown = action == KeyEvent.ACTION_DOWN
        val consumed = engine.handleKeyEvent(
            keyCode = event.keyCode,
            isDown = isDown,
            source = source
        )
        return if (consumed) true else super.onKeyEvent(event)
    }

    private fun classifyInputSource(event: KeyEvent): InputSourceType {
        if (event.deviceId <= 0) return InputSourceType.SCRCPY_VIRTUAL
        val dev = InputDevice.getDevice(event.deviceId) ?: return InputSourceType.SCRCPY_VIRTUAL
        val nameLower = dev.name.lowercase()
        return when {
            dev.isVirtual -> InputSourceType.SCRCPY_VIRTUAL
            nameLower.contains("scrcpy") || nameLower.contains("uhid") || nameLower.contains("aoa") ->
                InputSourceType.SCRCPY_UHID
            else -> InputSourceType.HARDWARE_USB
        }
    }

    private fun screenDimensions(): Pair<Float, Float> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat().coerceAtLeast(1f) to bounds.height().toFloat().coerceAtLeast(1f)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.toFloat().coerceAtLeast(1f) to dm.heightPixels.toFloat().coerceAtLeast(1f)
        }
    }

    override fun dispatchTap(xRatio: Float, yRatio: Float, durationMs: Long) {
        val (w, h) = screenDimensions()
        val px = (xRatio.coerceIn(0.01f, 0.99f) * w)
        val py = (yRatio.coerceIn(0.01f, 0.99f) * h)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(15L, 2000L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    override fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ) {
        val (w, h) = screenDimensions()
        val sx = startX.coerceIn(0.01f, 0.99f) * w
        val sy = startY.coerceIn(0.01f, 0.99f) * h
        val ex = endX.coerceIn(0.01f, 0.99f) * w
        val ey = endY.coerceIn(0.01f, 0.99f) * h
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(18L, 1500L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    override fun dispatchDragSegment(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ) {
        dispatchSwipe(startX, startY, endX, endY, durationMs)
    }

    override fun dispatchMultiPoints(points: List<ActiveTouchPoint>) {
        if (points.isEmpty()) return
        val (w, h) = screenDimensions()
        val builder = GestureDescription.Builder()
        points.take(5).forEach { pt ->
            val sx = pt.originXRatio.coerceIn(0.01f, 0.99f) * w
            val sy = pt.originYRatio.coerceIn(0.01f, 0.99f) * h
            val ex = pt.xRatio.coerceIn(0.01f, 0.99f) * w
            val ey = pt.yRatio.coerceIn(0.01f, 0.99f) * h
            val path = Path().apply {
                moveTo(sx, sy)
                if (sx != ex || sy != ey) lineTo(ex, ey)
            }
            builder.addStroke(GestureDescription.StrokeDescription(path, 0L, 45L))
        }
        dispatchGesture(builder.build(), null, null)
    }
}
