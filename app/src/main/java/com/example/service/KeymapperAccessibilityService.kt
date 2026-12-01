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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class KeymapperAccessibilityService : AccessibilityService(), TouchGestureDispatcher {

    private val engine by lazy { (application as KeymapperApp).runtimeEngine }

    // Continuous multi-touch stroke tracker (API 26+) so simultaneous WASD + Aim + Fire never cancel each other
    private val liveStrokes = ConcurrentHashMap<Int, TrackedStroke>()
    private val dispatchInFlight = AtomicBoolean(false)

    private data class TrackedStroke(
        val stroke: GestureDescription.StrokeDescription,
        val lastX: Float,
        val lastY: Float
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        engine.registerGestureDispatcher(this)
        engine.appendLog(InputSourceType.SCRCPY_UHID, "Accessibility Multi-Touch Engine CONNECTED")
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
        releaseAllPointers()
        engine.panicReleaseAll()
    }

    override fun onDestroy() {
        releaseAllPointers()
        engine.panicReleaseAll()
        engine.registerGestureDispatcher(null)
        super.onDestroy()
    }

    /**
     * Accepts BOTH physical/UHID keyboard devices AND virtual scrcpy events
     * (deviceId == -1 / KeyCharacterMap.VIRTUAL_KEYBOARD) so scrcpy works with or without --keyboard=uhid.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val action = event.action
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) {
            return super.onKeyEvent(event)
        }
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
        if (liveStrokes.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Active continuous multi-touch frame compositor will include the tap seamlessly
            return
        }
        val (w, h) = screenDimensions()
        val px = (xRatio.coerceIn(0.01f, 0.99f) * w)
        val py = (yRatio.coerceIn(0.01f, 0.99f) * h)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(15L, 2000L))
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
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
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    override fun dispatchDragSegment(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && liveStrokes.isNotEmpty()) {
            // Handled cohesively by syncActivePointers so simultaneous fingers stay unbroken
            return
        }
        dispatchSwipe(startX, startY, endX, endY, durationMs)
    }

    /**
     * Synchronized Multi-Touch Compositor:
     * Merges all currently held virtual fingers (WASD stick, FPS camera look, Hold/ADS, Racing steer,
     * MOBA skill-shot, Tap/Turbo) into one unified multi-stroke GestureDescription with willContinue = true
     * on API 26+, preventing Android from cancelling held movement when another button is pressed.
     */
    override fun syncActivePointers(points: List<ActiveTouchPoint>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!dispatchInFlight.compareAndSet(false, true)) return

        val (w, h) = screenDimensions()
        val builder = GestureDescription.Builder()
        var strokeCount = 0
        val currentIds = points.map { it.pointerId }.toSet()
        val nextMap = HashMap<Int, TrackedStroke>()

        // 1. Continue or start every active pointer (up to 10 OS max)
        points.take(10).forEach { pt ->
            val tx = pt.xRatio.coerceIn(0.01f, 0.99f) * w
            val ty = pt.yRatio.coerceIn(0.01f, 0.99f) * h
            val prev = liveStrokes[pt.pointerId]

            val stroke = if (prev != null) {
                val path = Path().apply {
                    moveTo(prev.lastX, prev.lastY)
                    if (prev.lastX != tx || prev.lastY != ty) lineTo(tx, ty)
                }
                prev.stroke.continueStroke(path, 0L, FRAME_DURATION_MS, true)
            } else {
                val ox = pt.originXRatio.coerceIn(0.01f, 0.99f) * w
                val oy = pt.originYRatio.coerceIn(0.01f, 0.99f) * h
                val path = Path().apply {
                    moveTo(ox, oy)
                    if (ox != tx || oy != ty) lineTo(tx, ty)
                }
                GestureDescription.StrokeDescription(path, 0L, FRAME_DURATION_MS, true)
            }
            builder.addStroke(stroke)
            nextMap[pt.pointerId] = TrackedStroke(stroke, tx, ty)
            strokeCount++
        }

        // 2. Cleanly lift pointers that were released since the previous frame
        liveStrokes.forEach { (id, prev) ->
            if (!currentIds.contains(id) && strokeCount < 10) {
                val liftPath = Path().apply { moveTo(prev.lastX, prev.lastY) }
                val liftStroke = prev.stroke.continueStroke(liftPath, 0L, 12L, false)
                builder.addStroke(liftStroke)
                strokeCount++
            }
        }

        liveStrokes.clear()
        liveStrokes.putAll(nextMap)

        if (strokeCount == 0) {
            dispatchInFlight.set(false)
            return
        }

        val dispatched = dispatchGesture(
            builder.build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    dispatchInFlight.set(false)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    liveStrokes.clear()
                    dispatchInFlight.set(false)
                }
            },
            null
        )
        if (!dispatched) {
            liveStrokes.clear()
            dispatchInFlight.set(false)
        }
    }

    override fun releaseAllPointers() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && liveStrokes.isNotEmpty()) {
            val builder = GestureDescription.Builder()
            var count = 0
            liveStrokes.values.take(10).forEach { prev ->
                val path = Path().apply { moveTo(prev.lastX, prev.lastY) }
                builder.addStroke(prev.stroke.continueStroke(path, 0L, 12L, false))
                count++
            }
            liveStrokes.clear()
            if (count > 0) {
                runCatching { dispatchGesture(builder.build(), null, null) }
            }
        } else {
            liveStrokes.clear()
        }
        dispatchInFlight.set(false)
    }

    companion object {
        private const val FRAME_DURATION_MS = 22L
    }
}
