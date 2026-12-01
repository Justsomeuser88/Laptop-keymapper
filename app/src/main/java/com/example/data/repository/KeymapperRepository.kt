package com.example.data.repository

import android.content.Context
import android.view.KeyEvent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.db.KeymapperDao
import com.example.data.db.StarterTemplates
import com.example.data.db.toDomain
import com.example.data.db.toEntity
import com.example.data.model.GameGenre
import com.example.data.model.KeyBinding
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroActionType
import com.example.data.model.MacroSequence
import com.example.data.model.MacroStep
import com.example.data.model.ScrcpyConfig
import com.example.data.model.SteeringCurveType
import com.example.data.model.WidgetType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pc_keymapper_prefs")

data class AppPreferences(
    val hapticFeedback: Boolean = true,
    val autoSwitchByApp: Boolean = true,
    val ghostToggleKeyCode: Int = KeyEvent.KEYCODE_F9,
    val panicKeyCode: Int = KeyEvent.KEYCODE_F10,
    val scrcpyConfig: ScrcpyConfig = ScrcpyConfig()
)

class KeymapperRepository(
    private val context: Context,
    private val dao: KeymapperDao
) {
    private object PrefKeys {
        val HAPTIC = booleanPreferencesKey("haptic_feedback")
        val AUTO_SWITCH = booleanPreferencesKey("auto_switch_by_app")
        val GHOST_KEY = intPreferencesKey("ghost_toggle_key")
        val PANIC_KEY = intPreferencesKey("panic_key")
        val SCRCPY_UHID_KB = booleanPreferencesKey("scrcpy_uhid_kb")
        val SCRCPY_UHID_MOUSE = booleanPreferencesKey("scrcpy_uhid_mouse")
        val SCRCPY_UHID_PAD = booleanPreferencesKey("scrcpy_uhid_pad")
        val SCRCPY_FPS = intPreferencesKey("scrcpy_fps")
        val SCRCPY_BITRATE = intPreferencesKey("scrcpy_bitrate")
        val SCRCPY_SCREEN_OFF = booleanPreferencesKey("scrcpy_screen_off")
        val SCRCPY_STAY_AWAKE = booleanPreferencesKey("scrcpy_stay_awake")
        val SCRCPY_NO_AUDIO = booleanPreferencesKey("scrcpy_no_audio")
        val SCRCPY_FULLSCREEN = booleanPreferencesKey("scrcpy_fullscreen")
        val BRIDGE_PORT = intPreferencesKey("bridge_port")
    }

    val profiles: Flow<List<KeymapProfile>> = dao.observeProfiles().map { list ->
        list.map { it.toDomain() }
    }

    val activeProfile: Flow<KeymapProfile?> = dao.observeActiveProfile().map { it?.toDomain() }

    val allBindings: Flow<List<KeyBinding>> = dao.observeAllBindings().map { list ->
        list.map { it.toDomain() }
    }

    val macros: Flow<List<MacroSequence>> = combine(
        dao.observeMacros(),
        dao.observeAllMacroSteps()
    ) { macroEntities, stepEntities ->
        val stepsByMacro = stepEntities.groupBy { it.macroId }
        macroEntities.map { m ->
            m.toDomain((stepsByMacro[m.id] ?: emptyList()).map { it.toDomain() })
        }
    }

    val preferences: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        AppPreferences(
            hapticFeedback = prefs[PrefKeys.HAPTIC] ?: true,
            autoSwitchByApp = prefs[PrefKeys.AUTO_SWITCH] ?: true,
            ghostToggleKeyCode = prefs[PrefKeys.GHOST_KEY] ?: KeyEvent.KEYCODE_F9,
            panicKeyCode = prefs[PrefKeys.PANIC_KEY] ?: KeyEvent.KEYCODE_F10,
            scrcpyConfig = ScrcpyConfig(
                uhidKeyboard = prefs[PrefKeys.SCRCPY_UHID_KB] ?: true,
                uhidMouse = prefs[PrefKeys.SCRCPY_UHID_MOUSE] ?: true,
                uhidGamepad = prefs[PrefKeys.SCRCPY_UHID_PAD] ?: false,
                maxFps = prefs[PrefKeys.SCRCPY_FPS] ?: 120,
                videoBitrateMbps = prefs[PrefKeys.SCRCPY_BITRATE] ?: 16,
                turnScreenOff = prefs[PrefKeys.SCRCPY_SCREEN_OFF] ?: false,
                stayAwake = prefs[PrefKeys.SCRCPY_STAY_AWAKE] ?: true,
                noAudio = prefs[PrefKeys.SCRCPY_NO_AUDIO] ?: false,
                fullscreen = prefs[PrefKeys.SCRCPY_FULLSCREEN] ?: false,
                tcpBridgePort = prefs[PrefKeys.BRIDGE_PORT] ?: 27189
            )
        )
    }

    fun observeBindings(profileId: Long): Flow<List<KeyBinding>> =
        dao.observeBindingsForProfile(profileId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureSeeded() {
        StarterTemplates.seedIfEmpty(dao)
    }

    suspend fun setActiveProfile(profileId: Long) {
        dao.setActiveProfile(profileId)
    }

    suspend fun createProfile(name: String, genre: GameGenre, packageName: String = ""): Long {
        val id = dao.insertProfile(
            KeymapProfile(
                name = name.trim().ifEmpty { "${genre.shortTag} Profile" },
                genre = genre,
                targetPackageName = packageName.trim(),
                isActive = false
            ).toEntity()
        )
        val starter = StarterTemplates.defaultBindingsForGenre(id, genre).map { it.toEntity() }
        dao.insertBindings(starter)
        dao.setActiveProfile(id)
        return id
    }

    suspend fun cloneProfile(sourceId: Long): Long? {
        val src = dao.getProfileById(sourceId)?.toDomain() ?: return null
        val srcBindings = dao.getBindingsForProfile(sourceId).map { it.toDomain() }
        val newId = dao.insertProfile(
            src.copy(
                id = 0L,
                name = "${src.name} Copy",
                isActive = false,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
        dao.insertBindings(srcBindings.map { it.copy(id = 0L, profileId = newId).toEntity() })
        return newId
    }

    suspend fun updateProfile(profile: KeymapProfile) {
        dao.updateProfile(profile.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteProfile(profileId: Long) {
        dao.deleteProfile(profileId)
    }

    suspend fun addBinding(binding: KeyBinding): Long = dao.insertBinding(binding.toEntity())

    suspend fun updateBinding(binding: KeyBinding) = dao.updateBinding(binding.toEntity())

    suspend fun deleteBinding(bindingId: Long) = dao.deleteBinding(bindingId)

    suspend fun saveMacro(macro: MacroSequence): Long =
        dao.upsertMacroWithSteps(macro.toEntity(), macro.steps.map { it.toEntity() })

    suspend fun deleteMacro(macroId: Long) = dao.deleteMacro(macroId)

    suspend fun updateScrcpyConfig(config: ScrcpyConfig) {
        context.settingsDataStore.edit { prefs ->
            prefs[PrefKeys.SCRCPY_UHID_KB] = config.uhidKeyboard
            prefs[PrefKeys.SCRCPY_UHID_MOUSE] = config.uhidMouse
            prefs[PrefKeys.SCRCPY_UHID_PAD] = config.uhidGamepad
            prefs[PrefKeys.SCRCPY_FPS] = config.maxFps
            prefs[PrefKeys.SCRCPY_BITRATE] = config.videoBitrateMbps
            prefs[PrefKeys.SCRCPY_SCREEN_OFF] = config.turnScreenOff
            prefs[PrefKeys.SCRCPY_STAY_AWAKE] = config.stayAwake
            prefs[PrefKeys.SCRCPY_NO_AUDIO] = config.noAudio
            prefs[PrefKeys.SCRCPY_FULLSCREEN] = config.fullscreen
            prefs[PrefKeys.BRIDGE_PORT] = config.tcpBridgePort
        }
    }

    suspend fun updatePreferences(haptic: Boolean, autoSwitch: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[PrefKeys.HAPTIC] = haptic
            prefs[PrefKeys.AUTO_SWITCH] = autoSwitch
        }
    }

    suspend fun exportProfileToJson(profileId: Long): String {
        val profile = dao.getProfileById(profileId)?.toDomain()
            ?: throw IllegalArgumentException("Profile not found")
        val bindings = dao.getBindingsForProfile(profileId).map { it.toDomain() }
        return ProfileJsonSerializer.serialize(profile, bindings)
    }

    suspend fun importProfileFromJson(jsonText: String): Long {
        val (profile, bindings) = ProfileJsonSerializer.deserialize(jsonText)
        val newId = dao.insertProfile(
            profile.copy(id = 0L, isActive = false, updatedAt = System.currentTimeMillis()).toEntity()
        )
        dao.insertBindings(bindings.map { it.copy(id = 0L, profileId = newId).toEntity() })
        dao.setActiveProfile(newId)
        return newId
    }
}

object ProfileJsonSerializer {
    fun serialize(profile: KeymapProfile, bindings: List<KeyBinding>): String {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("app", "PC Keymapper Keys")

        val p = JSONObject().apply {
            put("name", profile.name)
            put("genre", profile.genre.name)
            put("targetPackageName", profile.targetPackageName)
            put("hudOpacity", profile.hudOpacity.toDouble())
            put("showKeyLabels", profile.showKeyLabels)
            put("mouseSensitivityX", profile.mouseSensitivityX.toDouble())
            put("mouseSensitivityY", profile.mouseSensitivityY.toDouble())
            put("recoilEnabled", profile.recoilEnabled)
            put("recoilStrength", profile.recoilStrength.toDouble())
            put("racingCurveType", profile.racingCurveType.name)
            put("racingRampMs", profile.racingRampMs)
            put("racingReturnSpeed", profile.racingReturnSpeed.toDouble())
            put("sprintExtendFactor", profile.sprintExtendFactor.toDouble())
            put("mobaCastRadius", profile.mobaCastRadius.toDouble())
        }
        root.put("profile", p)

        val arr = JSONArray()
        bindings.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("type", b.type.name)
                    put("primaryKeyCode", b.primaryKeyCode)
                    put("keyLabel", b.keyLabel)
                    put("secondaryKeyUp", b.secondaryKeyUp)
                    put("secondaryKeyDown", b.secondaryKeyDown)
                    put("secondaryKeyLeft", b.secondaryKeyLeft)
                    put("secondaryKeyRight", b.secondaryKeyRight)
                    put("sprintKeyCode", b.sprintKeyCode)
                    put("cancelKeyCode", b.cancelKeyCode)
                    put("xRatio", b.xRatio.toDouble())
                    put("yRatio", b.yRatio.toDouble())
                    put("radiusRatio", b.radiusRatio.toDouble())
                    put("endXRatio", b.endXRatio.toDouble())
                    put("endYRatio", b.endYRatio.toDouble())
                    put("turboCps", b.turboCps)
                    put("sensitivityScale", b.sensitivityScale.toDouble())
                    put("labelOverride", b.labelOverride)
                }
            )
        }
        root.put("bindings", arr)
        return root.toString(2)
    }

    fun deserialize(rawJson: String): Pair<KeymapProfile, List<KeyBinding>> {
        val root = JSONObject(rawJson)
        val p = root.getJSONObject("profile")
        val profile = KeymapProfile(
            name = p.optString("name", "Imported Profile"),
            genre = runCatching { GameGenre.valueOf(p.optString("genre", "CUSTOM")) }.getOrDefault(GameGenre.CUSTOM),
            targetPackageName = p.optString("targetPackageName", ""),
            hudOpacity = p.optDouble("hudOpacity", 0.78).toFloat().coerceIn(0f, 1f),
            showKeyLabels = p.optBoolean("showKeyLabels", true),
            mouseSensitivityX = p.optDouble("mouseSensitivityX", 1.35).toFloat().coerceIn(0.2f, 4.0f),
            mouseSensitivityY = p.optDouble("mouseSensitivityY", 1.15).toFloat().coerceIn(0.2f, 4.0f),
            recoilEnabled = p.optBoolean("recoilEnabled", false),
            recoilStrength = p.optDouble("recoilStrength", 0.28).toFloat().coerceIn(0f, 1f),
            racingCurveType = runCatching { SteeringCurveType.valueOf(p.optString("racingCurveType", "PROGRESSIVE")) }
                .getOrDefault(SteeringCurveType.PROGRESSIVE),
            racingRampMs = p.optInt("racingRampMs", 210).coerceIn(60, 600),
            racingReturnSpeed = p.optDouble("racingReturnSpeed", 1.6).toFloat().coerceIn(0.5f, 4f),
            sprintExtendFactor = p.optDouble("sprintExtendFactor", 1.45).toFloat().coerceIn(1f, 2f),
            mobaCastRadius = p.optDouble("mobaCastRadius", 0.14).toFloat().coerceIn(0.06f, 0.28f)
        )

        val arr = root.optJSONArray("bindings") ?: JSONArray()
        val bindings = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    KeyBinding(
                        profileId = 0L,
                        type = runCatching { WidgetType.valueOf(o.optString("type", "TAP")) }.getOrDefault(WidgetType.TAP),
                        primaryKeyCode = o.optInt("primaryKeyCode", KeyEvent.KEYCODE_SPACE),
                        keyLabel = o.optString("keyLabel", "KEY"),
                        secondaryKeyUp = o.optInt("secondaryKeyUp", KeyEvent.KEYCODE_W),
                        secondaryKeyDown = o.optInt("secondaryKeyDown", KeyEvent.KEYCODE_S),
                        secondaryKeyLeft = o.optInt("secondaryKeyLeft", KeyEvent.KEYCODE_A),
                        secondaryKeyRight = o.optInt("secondaryKeyRight", KeyEvent.KEYCODE_D),
                        sprintKeyCode = o.optInt("sprintKeyCode", KeyEvent.KEYCODE_SHIFT_LEFT),
                        cancelKeyCode = o.optInt("cancelKeyCode", -102),
                        xRatio = o.optDouble("xRatio", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        yRatio = o.optDouble("yRatio", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        radiusRatio = o.optDouble("radiusRatio", 0.06).toFloat().coerceIn(0.03f, 0.25f),
                        endXRatio = o.optDouble("endXRatio", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        endYRatio = o.optDouble("endYRatio", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        turboCps = o.optInt("turboCps", 14).coerceIn(4, 30),
                        sensitivityScale = o.optDouble("sensitivityScale", 1.0).toFloat().coerceIn(0.2f, 3f),
                        labelOverride = o.optString("labelOverride", "")
                    )
                )
            }
        }
        return profile to bindings
    }
}
