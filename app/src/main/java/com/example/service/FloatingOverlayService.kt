package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.KeymapperApp
import com.example.MainActivity
import com.example.R
import com.example.data.model.ActiveTouchPoint
import com.example.data.model.KeyBinding
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.OverlayControlState
import com.example.data.model.WidgetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * In-Game Floating Overlay Service:
 * 1) Full-screen Keymap Overlay Canvas — touch-transparent in Play Mode,
 *    draggable/editable right on top of any running game in Edit Mode!
 * 2) Draggable Matte-Graphite Floating Dock Pill + Expandable In-Game Command Bar
 *    with Show/Hide Keys (Ghost Mode), Opacity cycle, +Add Key palette, Quick Profile Switch,
 *    Inline Key Rebind Inspector, Latency indicator, and Panic Release.
 */
class FloatingOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app by lazy { application as KeymapperApp }
    private val engine by lazy { app.runtimeEngine }
    private val repository by lazy { app.repository }
    private val windowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private var canvasView: OverlayKeymapCanvasView? = null
    private var canvasParams: WindowManager.LayoutParams? = null

    private var dockContainer: LinearLayout? = null
    private var dockParams: WindowManager.LayoutParams? = null
    private var commandBarScroll: HorizontalScrollView? = null
    private var addPaletteScroll: HorizontalScrollView? = null
    private var inspectorScroll: HorizontalScrollView? = null
    private var inspectorBar: LinearLayout? = null

    private var pillLabelView: TextView? = null
    private var editBtnView: TextView? = null
    private var hideBtnView: TextView? = null
    private var opacityBtnView: TextView? = null
    private var recoilBtnView: TextView? = null
    private var profileBtnView: TextView? = null
    private var latencyBadgeView: TextView? = null

    private var showAddPalette = false
    private var selectedBinding: KeyBinding? = null
    private var awaitingRebindForId: Long? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            teardownOverlays()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        promoteForeground()
        if (canvasView == null) {
            setupOverlays()
            observeEngineState()
        }
        engine.setOverlayRunning(true)
        return START_STICKY
    }

    private fun promoteForeground() {
        ensureNotificationChannel()
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_hud_title))
            .setContentText(getString(R.string.notification_hud_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.notification_channel_hud),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlays() {
        // 1. Fullscreen Keymap Canvas Layer
        val cView = OverlayKeymapCanvasView(
            context = this,
            onBindingMoved = { updated ->
                scope.launch { repository.updateBinding(updated) }
            },
            onBindingSelected = { binding ->
                selectedBinding = binding
                showAddPalette = false
                refreshInspectorBar()
                addPaletteScroll?.visibility = View.GONE
            }
        )
        val cParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            PLAY_MODE_CANVAS_FLAGS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(cView, cParams)
        canvasView = cView
        canvasParams = cParams

        // 2. Draggable Matte-Graphite Floating Dock + Command Bar
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBackground(COLOR_GRAPHITE, COLOR_AMBER, dp(16))
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        val pillBtn = TextView(this).apply {
            text = "◆ PK"
            setTextColor(COLOR_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }
        pillLabelView = pillBtn

        val latBadge = TextView(this).apply {
            text = "READY"
            setTextColor(COLOR_EMERALD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(4), dp(2), dp(6), dp(2))
        }
        latencyBadgeView = latBadge

        // Expandable Command Bar
        val cmdRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val editBtn = makeHudChip("EDIT", COLOR_AMBER) {
            val nextEdit = !engine.overlayState.value.isEditMode
            engine.setEditMode(nextEdit)
            if (!nextEdit) {
                selectedBinding = null
                showAddPalette = false
                awaitingRebindForId = null
                engine.onCaptureNextKey = null
                addPaletteScroll?.visibility = View.GONE
                inspectorScroll?.visibility = View.GONE
            }
        }.also { editBtnView = it }

        val addBtn = makeHudChip("+ KEY", COLOR_CYAN) {
            if (!engine.overlayState.value.isEditMode) {
                engine.setEditMode(true)
            }
            showAddPalette = !showAddPalette
            selectedBinding = null
            inspectorScroll?.visibility = View.GONE
            addPaletteScroll?.visibility = if (showAddPalette) View.VISIBLE else View.GONE
        }

        val hideBtn = makeHudChip("HIDE", COLOR_TEXT) {
            engine.toggleShowKeys()
        }.also { hideBtnView = it }

        val opacityBtn = makeHudChip("80%", COLOR_TEXT_MUTED) {
            val cur = engine.overlayState.value.hudOpacity
            val next = when {
                cur > 0.85f -> 0.70f
                cur > 0.55f -> 0.40f
                cur > 0.25f -> 0.15f
                else -> 0.95f
            }
            engine.setHudOpacity(next)
        }.also { opacityBtnView = it }

        val recoilBtn = makeHudChip("REC", COLOR_TEXT_MUTED) {
            engine.toggleRecoilStabilizer()
        }.also { recoilBtnView = it }

        val profileBtn = makeHudChip("PROFILE", COLOR_TEXT) {
            val profiles = engine.overlayState.value.allProfiles
            val curId = engine.overlayState.value.activeProfile?.id
            if (profiles.size > 1) {
                val idx = profiles.indexOfFirst { it.id == curId }.coerceAtLeast(0)
                val next = profiles[(idx + 1) % profiles.size]
                scope.launch { repository.setActiveProfile(next.id) }
            }
        }.also { profileBtnView = it }

        val panicBtn = makeHudChip("PANIC", COLOR_CRIMSON) {
            engine.panicReleaseAll()
        }

        val closeBtn = makeHudChip("✕", COLOR_CRIMSON) {
            teardownOverlays()
            stopSelf()
        }

        listOf(editBtn, addBtn, hideBtn, opacityBtn, recoilBtn, profileBtn, panicBtn, closeBtn).forEach {
            cmdRow.addView(it)
        }

        val cmdScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(cmdRow)
        }
        commandBarScroll = cmdScroll

        topRow.addView(pillBtn)
        topRow.addView(latBadge)
        topRow.addView(cmdScroll)
        root.addView(topRow)

        // Sub-Row: +Add Widget Palette (in-game)
        val paletteRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pillBackground(COLOR_GRAPHITE_DARK, COLOR_BORDER, dp(12))
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        WidgetType.entries.forEach { widgetType ->
            paletteRow.addView(
                makeHudChip("+ ${widgetType.badgeCode}", COLOR_AMBER) {
                    addNewWidgetInGame(widgetType)
                }
            )
        }
        val paletteScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            setPadding(0, dp(4), 0, 0)
            addView(paletteRow)
        }
        addPaletteScroll = paletteScroll
        root.addView(paletteScroll)

        // Sub-Row: Inline Selected Key Inspector (Rebind, Quick Keys, Size-, Size+, Delete)
        val inspector = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBackground(COLOR_GRAPHITE_DARK, COLOR_AMBER, dp(12))
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        inspectorBar = inspector
        val inspScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            setPadding(0, dp(4), 0, 0)
            addView(inspector)
        }
        inspectorScroll = inspScroll
        root.addView(inspScroll)

        val dParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(14)
            y = dp(48)
        }

        // Drag pill OR tap to expand/collapse command bar
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var moved = false
        pillBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = dParams.x
                    initialY = dParams.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) moved = true
                    dParams.x = (initialX + dx).coerceAtLeast(0)
                    dParams.y = (initialY + dy).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(root, dParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val nextExpand = !engine.overlayState.value.isMenuExpanded
                        engine.setMenuExpanded(nextExpand)
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(root, dParams)
        dockContainer = root
        dockParams = dParams
    }

    private fun observeEngineState() {
        scope.launch {
            engine.overlayState.collectLatest { state ->
                updateOverlayUi(state)
            }
        }
        scope.launch {
            engine.telemetry.collectLatest { tel ->
                canvasView?.updateLiveTelemetry(tel.pressedKeyCodes, tel.activeTouches)
                val badgeText = when {
                    tel.latencyMs > 0.05f -> "${String.format("%.1f", tel.latencyMs)}ms"
                    tel.pollingHz > 0 -> "${tel.pollingHz}Hz"
                    tel.accessibilityConnected -> "LIVE"
                    else -> "HUD"
                }
                latencyBadgeView?.text = badgeText
            }
        }
    }

    private fun updateOverlayUi(state: OverlayControlState) {
        canvasView?.updateState(
            bindings = state.bindings,
            isEditMode = state.isEditMode,
            showKeys = state.showKeyBadges,
            hudOpacity = state.hudOpacity,
            selectedId = selectedBinding?.id
        )

        // Switch canvas touchability cleanly between Play Mode (pass-through) and Edit Mode (interactive)
        val cView = canvasView
        val cParams = canvasParams
        if (cView != null && cParams != null) {
            val targetFlags = if (state.isEditMode) EDIT_MODE_CANVAS_FLAGS else PLAY_MODE_CANVAS_FLAGS
            if (cParams.flags != targetFlags) {
                cParams.flags = targetFlags
                runCatching { windowManager.updateViewLayout(cView, cParams) }
            }
        }

        commandBarScroll?.visibility = if (state.isMenuExpanded) View.VISIBLE else View.GONE
        if (!state.isMenuExpanded) {
            addPaletteScroll?.visibility = View.GONE
            inspectorScroll?.visibility = View.GONE
        }

        editBtnView?.text = if (state.isEditMode) "SAVE" else "EDIT"
        editBtnView?.setTextColor(if (state.isEditMode) COLOR_EMERALD else COLOR_AMBER)

        hideBtnView?.text = if (state.showKeyBadges) "HIDE" else "SHOW"
        hideBtnView?.setTextColor(if (state.showKeyBadges) COLOR_TEXT else COLOR_AMBER)

        opacityBtnView?.text = "${(state.hudOpacity * 100).toInt()}%"
        val recoilOn = state.activeProfile?.recoilEnabled == true
        recoilBtnView?.text = if (recoilOn) "REC ON" else "REC"
        recoilBtnView?.setTextColor(if (recoilOn) COLOR_EMERALD else COLOR_TEXT_MUTED)
        profileBtnView?.text = state.activeProfile?.genre?.shortTag ?: "PROF"

        // Keep selected binding synchronized with latest Room state
        selectedBinding?.let { sel ->
            selectedBinding = state.bindings.firstOrNull { it.id == sel.id }
            refreshInspectorBar()
        }
    }

    private fun addNewWidgetInGame(type: WidgetType) {
        val profile = engine.overlayState.value.activeProfile ?: return
        val defaultKey = when (type) {
            WidgetType.WASD_STICK -> KeyEvent.KEYCODE_W to "WASD"
            WidgetType.FPS_AIM_ANCHOR -> KeyCodeCatalog.MOUSE_MOVE_ANCHOR to "AIM"
            WidgetType.TURBO_FIRE -> KeyCodeCatalog.MOUSE_LEFT to "LMB"
            WidgetType.MOBA_SKILL_SHOT -> KeyEvent.KEYCODE_Q to "Q"
            WidgetType.RACING_STEER -> KeyEvent.KEYCODE_A to "A / D"
            WidgetType.MACRO_TRIGGER -> KeyEvent.KEYCODE_U to "U"
            else -> KeyEvent.KEYCODE_F to "F"
        }
        val offset = ((engine.overlayState.value.bindings.size % 5) - 2) * 0.045f
        val newBinding = KeyBinding(
            profileId = profile.id,
            type = type,
            primaryKeyCode = defaultKey.first,
            keyLabel = defaultKey.second,
            xRatio = (0.50f + offset).coerceIn(0.15f, 0.85f),
            yRatio = (0.52f + offset).coerceIn(0.18f, 0.82f),
            radiusRatio = if (type == WidgetType.WASD_STICK || type == WidgetType.RACING_STEER) 0.11f else 0.058f,
            endXRatio = (0.65f + offset).coerceIn(0.15f, 0.88f),
            endYRatio = (0.42f + offset).coerceIn(0.18f, 0.82f),
            labelOverride = type.badgeCode
        )
        scope.launch {
            val id = repository.addBinding(newBinding)
            selectedBinding = newBinding.copy(id = id)
            showAddPalette = false
            addPaletteScroll?.visibility = View.GONE
            refreshInspectorBar()
        }
    }

    private fun refreshInspectorBar() {
        val bar = inspectorBar ?: return
        val scroll = inspectorScroll ?: return
        val sel = selectedBinding
        if (sel == null || !engine.overlayState.value.isEditMode) {
            scroll.visibility = View.GONE
            return
        }
        bar.removeAllViews()
        scroll.visibility = View.VISIBLE

        val title = TextView(this).apply {
            text = "${sel.keyLabel} (${sel.type.badgeCode})"
            setTextColor(COLOR_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(4), 0, dp(8), 0)
        }
        bar.addView(title)

        val isWaiting = awaitingRebindForId == sel.id
        bar.addView(
            makeHudChip(if (isWaiting) "PRESS KEY..." else "REBIND", if (isWaiting) COLOR_EMERALD else COLOR_CYAN) {
                awaitingRebindForId = sel.id
                refreshInspectorBar()
                engine.onCaptureNextKey = { code, label ->
                    awaitingRebindForId = null
                    scope.launch {
                        repository.updateBinding(sel.copy(primaryKeyCode = code, keyLabel = label))
                    }
                }
            }
        )

        // One-tap common rebind chips right inside the floating in-game inspector
        val quickKeys = listOf(
            KeyCodeCatalog.MOUSE_LEFT to "LMB",
            KeyCodeCatalog.MOUSE_RIGHT to "RMB",
            KeyEvent.KEYCODE_SPACE to "SPACE",
            KeyEvent.KEYCODE_Q to "Q",
            KeyEvent.KEYCODE_E to "E",
            KeyEvent.KEYCODE_R to "R",
            KeyEvent.KEYCODE_F to "F"
        )
        quickKeys.forEach { (code, lbl) ->
            bar.addView(
                makeHudChip(lbl, if (sel.primaryKeyCode == code) COLOR_AMBER else COLOR_TEXT_MUTED) {
                    awaitingRebindForId = null
                    engine.onCaptureNextKey = null
                    scope.launch {
                        repository.updateBinding(sel.copy(primaryKeyCode = code, keyLabel = lbl))
                    }
                }
            )
        }

        bar.addView(
            makeHudChip("SIZE -", COLOR_TEXT) {
                scope.launch {
                    repository.updateBinding(sel.copy(radiusRatio = (sel.radiusRatio - 0.01f).coerceAtLeast(0.035f)))
                }
            }
        )
        bar.addView(
            makeHudChip("SIZE +", COLOR_TEXT) {
                scope.launch {
                    repository.updateBinding(sel.copy(radiusRatio = (sel.radiusRatio + 0.01f).coerceAtMost(0.20f)))
                }
            }
        )
        bar.addView(
            makeHudChip("DEL", COLOR_CRIMSON) {
                selectedBinding = null
                awaitingRebindForId = null
                engine.onCaptureNextKey = null
                scope.launch { repository.deleteBinding(sel.id) }
                scroll.visibility = View.GONE
            }
        )
    }

    private fun makeHudChip(label: String, textColor: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.MONOSPACE
            background = pillBackground(COLOR_GRAPHITE_WELL, COLOR_BORDER, dp(8))
            setPadding(dp(9), dp(6), dp(9), dp(6))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun pillBackground(fillColor: Int, strokeColor: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun teardownOverlays() {
        engine.onCaptureNextKey = null
        engine.setOverlayRunning(false)
        canvasView?.let { runCatching { windowManager.removeView(it) } }
        dockContainer?.let { runCatching { windowManager.removeView(it) } }
        canvasView = null
        dockContainer = null
    }

    override fun onDestroy() {
        teardownOverlays()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_FLOATING_HUD"
        const val ACTION_STOP = "com.example.action.STOP_FLOATING_HUD"
        private const val CHANNEL_ID = "pc_keymapper_hud_channel"
        private const val NOTIFICATION_ID = 4201

        private const val PLAY_MODE_CANVAS_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        private const val EDIT_MODE_CANVAS_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        private val COLOR_GRAPHITE = Color.parseColor("#E616191D")
        private val COLOR_GRAPHITE_DARK = Color.parseColor("#F00E1012")
        private val COLOR_GRAPHITE_WELL = Color.parseColor("#FF1F242A")
        private val COLOR_BORDER = Color.parseColor("#FF38404A")
        private val COLOR_AMBER = Color.parseColor("#FFF59E0B")
        private val COLOR_EMERALD = Color.parseColor("#FF10B981")
        private val COLOR_CYAN = Color.parseColor("#FF38BDF8")
        private val COLOR_CRIMSON = Color.parseColor("#FFEF4444")
        private val COLOR_TEXT = Color.parseColor("#FFF1F3F5")
        private val COLOR_TEXT_MUTED = Color.parseColor("#FF94A3B8")

        fun start(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FloatingOverlayService::class.java).apply {
                    action = ACTION_STOP
                }
            )
        }
    }
}

/**
 * Hardware-styled high-FPS Canvas rendering key bindings over the live game
 * and handling direct touch-drag repositioning during In-Game Edit Mode.
 */
@SuppressLint("ViewConstructor")
private class OverlayKeymapCanvasView(
    context: Context,
    private val onBindingMoved: (KeyBinding) -> Unit,
    private val onBindingSelected: (KeyBinding?) -> Unit
) : View(context) {

    private var bindings: List<KeyBinding> = emptyList()
    private var isEditMode: Boolean = false
    private var showKeys: Boolean = true
    private var hudOpacity: Float = 0.78f
    private var selectedId: Long? = null
    private var pressedKeyCodes: Set<Int> = emptySet()
    private var activeTouches: List<ActiveTouchPoint> = emptyList()

    private var draggingBinding: KeyBinding? = null
    private var dragMoved = false
    private var downX = 0f
    private var downY = 0f

    private val editScrimPaint = Paint().apply {
        color = Color.parseColor("#330E1012")
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#28F59E0B")
        strokeWidth = 1.5f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFF1F3F5")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFB8C2CC")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val touchRipplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAF59E0B")
        style = Paint.Style.FILL
    }
    private val tempRect = RectF()

    fun updateState(
        bindings: List<KeyBinding>,
        isEditMode: Boolean,
        showKeys: Boolean,
        hudOpacity: Float,
        selectedId: Long?
    ) {
        this.bindings = bindings
        this.isEditMode = isEditMode
        this.showKeys = showKeys
        this.hudOpacity = hudOpacity
        this.selectedId = selectedId
        invalidate()
    }

    fun updateLiveTelemetry(pressed: Set<Int>, touches: List<ActiveTouchPoint>) {
        this.pressedKeyCodes = pressed
        this.activeTouches = touches
        if (showKeys || isEditMode) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val minDim = minOf(w, h)

        if (isEditMode) {
            canvas.drawRect(0f, 0f, w, h, editScrimPaint)
            // Subtle precision alignment grid while editing over the game
            val cols = 12
            val rows = 8
            for (i in 1 until cols) {
                val gx = w * i / cols
                canvas.drawLine(gx, 0f, gx, h, gridPaint)
            }
            for (j in 1 until rows) {
                val gy = h * j / rows
                canvas.drawLine(0f, gy, w, gy, gridPaint)
            }
        }

        if (!showKeys && !isEditMode) return

        val baseAlpha = ((if (isEditMode) 0.92f else hudOpacity) * 255).toInt().coerceIn(0, 255)

        bindings.forEach { b ->
            val cx = b.xRatio * w
            val cy = b.yRatio * h
            val r = (b.radiusRatio * minDim).coerceIn(36f, 220f)
            val isSelected = isEditMode && b.id == selectedId
            val isPressed = isBindingPressed(b)

            val accent = when {
                isPressed -> Color.parseColor("#FFFFB833")
                isSelected -> Color.parseColor("#FF10B981")
                b.type == WidgetType.FPS_AIM_ANCHOR -> Color.parseColor("#FF38BDF8")
                b.type == WidgetType.MOBA_SKILL_SHOT -> Color.parseColor("#FF38BDF8")
                b.type == WidgetType.MACRO_TRIGGER -> Color.parseColor("#FFEF4444")
                else -> Color.parseColor("#FFF59E0B")
            }

            fillPaint.color = if (isPressed) Color.parseColor("#FF3A2807") else Color.parseColor("#FF14171B")
            fillPaint.alpha = (baseAlpha * 0.78f).toInt()
            strokePaint.color = accent
            strokePaint.alpha = baseAlpha
            strokePaint.strokeWidth = if (isPressed || isSelected) 5f else 3f

            when (b.type) {
                WidgetType.RACING_STEER -> {
                    tempRect.set(cx - r * 1.35f, cy - r * 0.48f, cx + r * 1.35f, cy + r * 0.48f)
                    canvas.drawRoundRect(tempRect, r * 0.28f, r * 0.28f, fillPaint)
                    canvas.drawRoundRect(tempRect, r * 0.28f, r * 0.28f, strokePaint)
                }
                WidgetType.FPS_AIM_ANCHOR -> {
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, strokePaint)
                    canvas.drawLine(cx - r * 0.65f, cy, cx + r * 0.65f, cy, strokePaint)
                    canvas.drawLine(cx, cy - r * 0.65f, cx, cy + r * 0.65f, strokePaint)
                }
                WidgetType.SWIPE_FLICK -> {
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, strokePaint)
                    val ex = b.endXRatio * w
                    val ey = b.endYRatio * h
                    dashedPaint.color = accent
                    dashedPaint.alpha = baseAlpha
                    canvas.drawLine(cx, cy, ex, ey, dashedPaint)
                    canvas.drawCircle(ex, ey, r * 0.35f, strokePaint)
                }
                else -> {
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, strokePaint)
                }
            }

            labelPaint.alpha = baseAlpha
            labelPaint.textSize = (r * 0.44f).coerceIn(22f, 44f)
            canvas.drawText(b.keyLabel, cx, cy + labelPaint.textSize * 0.16f, labelPaint)

            if (b.labelOverride.isNotBlank()) {
                subLabelPaint.alpha = (baseAlpha * 0.85f).toInt()
                subLabelPaint.textSize = (r * 0.25f).coerceIn(14f, 24f)
                canvas.drawText(b.labelOverride, cx, cy + r * 0.64f, subLabelPaint)
            }
        }

        // Render live virtual touch vectors & ripples
        activeTouches.forEach { pt ->
            val tx = pt.xRatio * w
            val ty = pt.yRatio * h
            val ox = pt.originXRatio * w
            val oy = pt.originYRatio * h
            if (ox != tx || oy != ty) {
                strokePaint.color = Color.parseColor("#FFF59E0B")
                strokePaint.alpha = 210
                canvas.drawLine(ox, oy, tx, ty, strokePaint)
            }
            canvas.drawCircle(tx, ty, 18f, touchRipplePaint)
        }
    }

    private fun isBindingPressed(b: KeyBinding): Boolean {
        if (pressedKeyCodes.contains(b.primaryKeyCode)) return true
        return when (b.type) {
            WidgetType.WASD_STICK ->
                pressedKeyCodes.contains(b.secondaryKeyUp) ||
                    pressedKeyCodes.contains(b.secondaryKeyDown) ||
                    pressedKeyCodes.contains(b.secondaryKeyLeft) ||
                    pressedKeyCodes.contains(b.secondaryKeyRight)
            WidgetType.RACING_STEER ->
                pressedKeyCodes.contains(b.secondaryKeyLeft) ||
                    pressedKeyCodes.contains(b.secondaryKeyRight)
            else -> false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEditMode) return false
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val minDim = minOf(w, h)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragMoved = false
                val hit = bindings.minByOrNull { b ->
                    hypot(event.x - b.xRatio * w, event.y - b.yRatio * h)
                }?.takeIf { b ->
                    val r = (b.radiusRatio * minDim).coerceIn(48f, 220f)
                    hypot(event.x - b.xRatio * w, event.y - b.yRatio * h) <= r * 1.35f
                }
                draggingBinding = hit
                selectedId = hit?.id
                onBindingSelected(hit)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val active = draggingBinding ?: return true
                if (hypot(event.x - downX, event.y - downY) > 10f) dragMoved = true
                val newX = (event.x / w).coerceIn(0.03f, 0.97f)
                val newY = (event.y / h).coerceIn(0.04f, 0.96f)
                val updated = active.copy(xRatio = newX, yRatio = newY)
                draggingBinding = updated
                bindings = bindings.map { if (it.id == updated.id) updated else it }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val active = draggingBinding
                if (active != null && dragMoved) {
                    onBindingMoved(active)
                }
                draggingBinding = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
