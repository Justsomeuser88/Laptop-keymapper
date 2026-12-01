package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.KeyCodeCatalog
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.MacrosAndTuningScreen
import com.example.ui.screens.ProfilesScreen
import com.example.ui.screens.SandboxEditorScreen
import com.example.ui.screens.ScrcpyUsbScreen
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.GraphiteVoid
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.PrecisionAmberContainer
import com.example.ui.theme.PcKeymapperTheme
import com.example.ui.theme.TextMuted
import com.example.viewmodel.KeymapperViewModel
import kotlinx.coroutines.launch

private const val ROUTE_COCKPIT = "cockpit"
private const val ROUTE_PROFILES = "profiles"
private const val ROUTE_MACROS = "macros"
private const val ROUTE_USB = "usb"
private const val ROUTE_SANDBOX = "sandbox"

private data class NavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val TopLevelDestinations = listOf(
    NavDestination(ROUTE_COCKPIT, "Cockpit", Icons.Default.Dashboard, "nav_cockpit"),
    NavDestination(ROUTE_PROFILES, "Profiles", Icons.Default.FolderCopy, "nav_profiles"),
    NavDestination(ROUTE_MACROS, "Macros", Icons.Default.Tune, "nav_macros"),
    NavDestination(ROUTE_USB, "scrcpy USB", Icons.Default.Usb, "nav_usb")
)

class MainActivity : ComponentActivity() {

    private val viewModel: KeymapperViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PcKeymapperTheme {
                KeymapperRootApp(
                    viewModel = viewModel,
                    onRequestOverlayPermission = { openOverlaySettings() },
                    onOpenAccessibilitySettings = { openAccessibilitySettings() },
                    onWriteUriContent = { uri, text ->
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(text.toByteArray(Charsets.UTF_8))
                            }
                        }.isSuccess
                    },
                    onReadUriContent = { uri ->
                        runCatching {
                            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        }.getOrNull()
                    },
                    onCheckNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                        } else {
                            true
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemStatus()
    }

    /**
     * Forward physical, UHID, and scrcpy virtual keyboard events straight into the runtime engine
     * while the user is testing inside the in-app Touch Sandbox or rebinding keys.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK &&
            event.keyCode != KeyEvent.KEYCODE_VOLUME_UP &&
            event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN &&
            (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)
        ) {
            if (event.repeatCount == 0) {
                val handled = viewModel.dispatchSandboxKey(
                    keyCode = event.keyCode,
                    isDown = event.action == KeyEvent.ACTION_DOWN
                )
                if (handled) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private var lastMouseX = Float.NaN
    private var lastMouseY = Float.NaN

    /**
     * Forward scrcpy --mouse=uhid mouse hover deltas, scroll wheel, and mouse buttons
     * into the runtime engine for live testing in the Touch Sandbox.
     */
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if ((ev.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_SCROLL -> {
                    val vScroll = ev.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    if (vScroll != 0f) {
                        val code = if (vScroll > 0f) KeyCodeCatalog.MOUSE_WHEEL_UP else KeyCodeCatalog.MOUSE_WHEEL_DOWN
                        viewModel.dispatchSandboxKey(code, true)
                        viewModel.dispatchSandboxKey(code, false)
                    }
                }
                MotionEvent.ACTION_HOVER_MOVE -> {
                    val x = ev.x
                    val y = ev.y
                    if (!lastMouseX.isNaN() && !lastMouseY.isNaN()) {
                        val dx = x - lastMouseX
                        val dy = y - lastMouseY
                        if (dx != 0f || dy != 0f) {
                            viewModel.dispatchSandboxMouseDelta(dx, dy)
                        }
                    }
                    lastMouseX = x
                    lastMouseY = y
                }
                MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                    val isDown = ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS
                    val code = when (ev.actionButton) {
                        MotionEvent.BUTTON_PRIMARY -> KeyCodeCatalog.MOUSE_LEFT
                        MotionEvent.BUTTON_SECONDARY -> KeyCodeCatalog.MOUSE_RIGHT
                        MotionEvent.BUTTON_TERTIARY -> KeyCodeCatalog.MOUSE_MIDDLE
                        else -> null
                    }
                    if (code != null) {
                        viewModel.dispatchSandboxKey(code, isDown)
                    }
                }
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        runCatching { startActivity(intent) }
    }
}

@Composable
private fun KeymapperRootApp(
    viewModel: KeymapperViewModel,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onWriteUriContent: (Uri, String) -> Boolean,
    onReadUriContent: (Uri) -> String?,
    onCheckNotificationPermission: () -> Boolean
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_COCKPIT
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportActiveProfileJson()
                if (json != null && onWriteUriContent(uri, json)) {
                    viewModel.showMessage("Profile exported to JSON")
                } else {
                    viewModel.showMessage("Could not export profile JSON")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = onReadUriContent(uri)
            if (content != null) {
                viewModel.importProfileJson(content)
            } else {
                viewModel.showMessage("Failed to read JSON file")
            }
        }
    }

    val exportPythonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-python")
    ) { uri ->
        if (uri != null) {
            val script = viewModel.buildPythonBridgeScript()
            if (onWriteUriContent(uri, script)) {
                viewModel.showMessage("Saved pc_keymapper_bridge.py")
            } else {
                viewModel.showMessage("Failed to save Python script")
            }
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val showChrome = currentRoute != ROUTE_SANDBOX

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteVoid)
    ) {
        val useNavRail = maxWidth >= 680.dp && showChrome

        val navigateTopLevel: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        val ensureNotificationThen: (() -> Unit) -> Unit = { action ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !onCheckNotificationPermission()) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            action()
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = GraphiteVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = GraphiteSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(imageVector = dest.icon, contentDescription = dest.label)
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PrecisionAmber,
                                    selectedTextColor = PrecisionAmber,
                                    indicatorColor = PrecisionAmberContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = GraphiteSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = { Icon(imageVector = dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = PrecisionAmber,
                                    selectedTextColor = PrecisionAmber,
                                    indicatorColor = PrecisionAmberContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("${dest.testTag}_rail")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_COCKPIT,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_COCKPIT) {
                        CockpitScreen(
                            state = state,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onToggleFloatingHud = {
                                ensureNotificationThen {
                                    val launched = viewModel.toggleFloatingHud()
                                    if (!launched) onRequestOverlayPermission()
                                }
                            },
                            onToggleUsbBridge = {
                                ensureNotificationThen { viewModel.toggleUsbBridge() }
                            },
                            onToggleShowKeys = { viewModel.toggleShowKeys() },
                            onHudOpacityChanged = { viewModel.setHudOpacity(it) },
                            onPanicRelease = { viewModel.panicReleaseAll() },
                            onSelectProfile = { viewModel.activateProfile(it) },
                            onOpenSandbox = { navController.navigate(ROUTE_SANDBOX) },
                            onOpenUsbSetup = { navigateTopLevel(ROUTE_USB) },
                            onRefreshStatus = { viewModel.refreshSystemStatus() }
                        )
                    }

                    composable(ROUTE_PROFILES) {
                        ProfilesScreen(
                            state = state,
                            onActivateProfile = { viewModel.activateProfile(it) },
                            onEditProfileLayout = { id ->
                                viewModel.activateProfile(id)
                                navController.navigate(ROUTE_SANDBOX)
                            },
                            onCreateProfile = { name, genre, pkg ->
                                viewModel.createProfile(name, genre, pkg)
                            },
                            onCloneProfile = { viewModel.cloneProfile(it) },
                            onDeleteProfile = { viewModel.deleteProfile(it) },
                            onExportActiveProfile = {
                                val slug = (state.activeProfile?.name ?: "profile")
                                    .lowercase()
                                    .replace(Regex("[^a-z0-9]+"), "_")
                                exportJsonLauncher.launch("${slug}.pckm.json")
                            },
                            onImportProfile = {
                                importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }

                    composable(ROUTE_MACROS) {
                        MacrosAndTuningScreen(
                            state = state,
                            onSaveMacro = { viewModel.saveMacro(it) },
                            onDeleteMacro = { viewModel.deleteMacro(it) },
                            onSimulateMacro = { viewModel.simulateMacro(it) },
                            onUpdateProfile = { viewModel.updateProfile(it) }
                        )
                    }

                    composable(ROUTE_USB) {
                        ScrcpyUsbScreen(
                            state = state,
                            onToggleUsbBridge = {
                                ensureNotificationThen { viewModel.toggleUsbBridge() }
                            },
                            onSendLoopbackPing = { viewModel.sendBridgeLoopbackPing() },
                            onUpdateScrcpyConfig = { viewModel.updateScrcpyConfig(it) },
                            onExportPythonScript = {
                                exportPythonLauncher.launch("pc_keymapper_bridge.py")
                            },
                            onRefreshDevices = { viewModel.refreshSystemStatus() },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    }

                    composable(ROUTE_SANDBOX) {
                        SandboxEditorScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onAddWidget = { viewModel.addWidgetToActiveProfile(it) },
                            onUpdateBinding = { viewModel.updateBinding(it) },
                            onDeleteBinding = { viewModel.deleteBinding(it) },
                            onToggleShowKeys = { viewModel.toggleShowKeys() },
                            onDispatchSandboxKey = { code, down ->
                                viewModel.dispatchSandboxKey(code, down)
                            },
                            onDispatchSandboxMouseDelta = { dx, dy ->
                                viewModel.dispatchSandboxMouseDelta(dx, dy)
                            },
                            onArmKeyCapture = { cb -> viewModel.armKeyCapture(cb) },
                            onCancelKeyCapture = { viewModel.cancelKeyCapture() }
                        )
                    }
                }
            }
        }
    }
}
