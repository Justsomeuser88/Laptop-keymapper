package com.example.data.db

import android.content.Context
import android.view.KeyEvent
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.GameGenre
import com.example.data.model.KeyBinding
import com.example.data.model.KeyCodeCatalog
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroActionType
import com.example.data.model.MacroSequence
import com.example.data.model.MacroStep
import com.example.data.model.SteeringCurveType
import com.example.data.model.WidgetType

@Database(
    entities = [
        ProfileEntity::class,
        KeyBindingEntity::class,
        MacroEntity::class,
        MacroStepEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KeymapperDatabase : RoomDatabase() {
    abstract fun keymapperDao(): KeymapperDao

    companion object {
        @Volatile
        private var INSTANCE: KeymapperDatabase? = null

        fun getInstance(context: Context): KeymapperDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeymapperDatabase::class.java,
                    "pc_keymapper_keys.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object StarterTemplates {

    suspend fun seedIfEmpty(dao: KeymapperDao) {
        if (dao.countProfiles() > 0) return

        // Seed 3 signature pro combo macros first
        val uppercutMacroId = dao.upsertMacroWithSteps(
            MacroSequence(
                name = "Quarter-Circle EX Uppercut",
                genre = GameGenre.FIGHTING,
                triggerKeyCode = KeyEvent.KEYCODE_U,
                triggerKeyLabel = "U",
                loopWhileHeld = false,
                humanizeJitterMs = 3
            ).toEntity(),
            listOf(
                MacroStep(orderIndex = 0, actionType = MacroActionType.SWIPE, label = "Down → Forward Arc", startXRatio = 0.18f, startYRatio = 0.78f, endXRatio = 0.27f, endYRatio = 0.68f, durationMs = 55, delayAfterMs = 18),
                MacroStep(orderIndex = 1, actionType = MacroActionType.TAP, label = "Heavy Punch", startXRatio = 0.84f, startYRatio = 0.62f, durationMs = 38, delayAfterMs = 25),
                MacroStep(orderIndex = 2, actionType = MacroActionType.TAP, label = "EX Follow-Up", startXRatio = 0.89f, startYRatio = 0.50f, durationMs = 45, delayAfterMs = 20)
            ).map { it.toEntity() }
        )

        val dashComboMacroId = dao.upsertMacroWithSteps(
            MacroSequence(
                name = "Dash-Cancel Air Finisher",
                genre = GameGenre.FIGHTING,
                triggerKeyCode = KeyEvent.KEYCODE_O,
                triggerKeyLabel = "O",
                loopWhileHeld = false,
                humanizeJitterMs = 4
            ).toEntity(),
            listOf(
                MacroStep(orderIndex = 0, actionType = MacroActionType.TAP, label = "Light Starter", startXRatio = 0.74f, startYRatio = 0.72f, durationMs = 32, delayAfterMs = 45),
                MacroStep(orderIndex = 1, actionType = MacroActionType.SWIPE, label = "Forward Dash", startXRatio = 0.16f, startYRatio = 0.70f, endXRatio = 0.29f, endYRatio = 0.70f, durationMs = 40, delayAfterMs = 30),
                MacroStep(orderIndex = 2, actionType = MacroActionType.TAP, label = "Launcher Kick", startXRatio = 0.82f, startYRatio = 0.72f, durationMs = 38, delayAfterMs = 55),
                MacroStep(orderIndex = 3, actionType = MacroActionType.HOLD, label = "Air Super Finish", startXRatio = 0.88f, startYRatio = 0.48f, durationMs = 120, delayAfterMs = 20)
            ).map { it.toEntity() }
        )

        val quickPeekMacroId = dao.upsertMacroWithSteps(
            MacroSequence(
                name = "FPS Drop-Shot & Crouch",
                genre = GameGenre.FPS,
                triggerKeyCode = KeyEvent.KEYCODE_V,
                triggerKeyLabel = "V",
                loopWhileHeld = false,
                humanizeJitterMs = 5
            ).toEntity(),
            listOf(
                MacroStep(orderIndex = 0, actionType = MacroActionType.TAP, label = "Scope ADS", startXRatio = 0.90f, startYRatio = 0.44f, durationMs = 30, delayAfterMs = 15),
                MacroStep(orderIndex = 1, actionType = MacroActionType.HOLD, label = "Prone Drop", startXRatio = 0.84f, startYRatio = 0.85f, durationMs = 180, delayAfterMs = 10)
            ).map { it.toEntity() }
        )

        // 1. FPS / Battle Royale Pro (Default Active)
        val fpsId = dao.insertProfile(
            KeymapProfile(
                name = "FPS / Battle Royale Pro",
                genre = GameGenre.FPS,
                isActive = true,
                hudOpacity = 0.80f,
                showKeyLabels = true,
                mouseSensitivityX = 1.45f,
                mouseSensitivityY = 1.20f,
                recoilEnabled = true,
                recoilStrength = 0.30f,
                sprintExtendFactor = 1.48f
            ).toEntity()
        )
        dao.insertBindings(defaultBindingsForGenre(fpsId, GameGenre.FPS, quickPeekMacroId).map { it.toEntity() })

        // 2. MOBA Smart Cast
        val mobaId = dao.insertProfile(
            KeymapProfile(
                name = "MOBA Smart Cast",
                genre = GameGenre.MOBA,
                isActive = false,
                hudOpacity = 0.76f,
                showKeyLabels = true,
                mobaCastRadius = 0.145f
            ).toEntity()
        )
        dao.insertBindings(defaultBindingsForGenre(mobaId, GameGenre.MOBA, null).map { it.toEntity() })

        // 3. Fighting Combo Deck
        val fightId = dao.insertProfile(
            KeymapProfile(
                name = "Fighting Combo Deck",
                genre = GameGenre.FIGHTING,
                isActive = false,
                hudOpacity = 0.82f,
                showKeyLabels = true
            ).toEntity()
        )
        dao.insertBindings(
            defaultBindingsForGenre(fightId, GameGenre.FIGHTING, uppercutMacroId, dashComboMacroId)
                .map { it.toEntity() }
        )

        // 4. Racing Analog Pro
        val raceId = dao.insertProfile(
            KeymapProfile(
                name = "Racing Analog Pro",
                genre = GameGenre.RACING,
                isActive = false,
                hudOpacity = 0.74f,
                showKeyLabels = true,
                racingCurveType = SteeringCurveType.PROGRESSIVE,
                racingRampMs = 200,
                racingReturnSpeed = 1.7f
            ).toEntity()
        )
        dao.insertBindings(defaultBindingsForGenre(raceId, GameGenre.RACING, null).map { it.toEntity() })
    }

    fun defaultBindingsForGenre(
        profileId: Long,
        genre: GameGenre,
        primaryMacroId: Long? = null,
        secondaryMacroId: Long? = null
    ): List<KeyBinding> = when (genre) {
        GameGenre.FPS -> listOf(
            KeyBinding(profileId = profileId, type = WidgetType.WASD_STICK, primaryKeyCode = KeyEvent.KEYCODE_W, keyLabel = "WASD", xRatio = 0.17f, yRatio = 0.71f, radiusRatio = 0.115f, labelOverride = "MOVE"),
            KeyBinding(profileId = profileId, type = WidgetType.FPS_AIM_ANCHOR, primaryKeyCode = KeyCodeCatalog.MOUSE_MOVE_ANCHOR, keyLabel = "AIM", xRatio = 0.64f, yRatio = 0.44f, radiusRatio = 0.085f, labelOverride = "LOOK"),
            KeyBinding(profileId = profileId, type = WidgetType.TURBO_FIRE, primaryKeyCode = KeyCodeCatalog.MOUSE_LEFT, keyLabel = "LMB", xRatio = 0.86f, yRatio = 0.64f, radiusRatio = 0.068f, turboCps = 16, labelOverride = "FIRE"),
            KeyBinding(profileId = profileId, type = WidgetType.HOLD, primaryKeyCode = KeyCodeCatalog.MOUSE_RIGHT, keyLabel = "RMB", xRatio = 0.90f, yRatio = 0.44f, radiusRatio = 0.055f, labelOverride = "ADS"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_SPACE, keyLabel = "SPACE", xRatio = 0.91f, yRatio = 0.80f, radiusRatio = 0.052f, labelOverride = "JUMP"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_C, keyLabel = "C", xRatio = 0.82f, yRatio = 0.85f, radiusRatio = 0.048f, labelOverride = "CROUCH"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_R, keyLabel = "R", xRatio = 0.74f, yRatio = 0.84f, radiusRatio = 0.048f, labelOverride = "RELOAD"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_F, keyLabel = "F", xRatio = 0.65f, yRatio = 0.70f, radiusRatio = 0.046f, labelOverride = "LOOT"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_1, keyLabel = "1", xRatio = 0.43f, yRatio = 0.87f, radiusRatio = 0.045f, labelOverride = "WPN1"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_2, keyLabel = "2", xRatio = 0.54f, yRatio = 0.87f, radiusRatio = 0.045f, labelOverride = "WPN2"),
            KeyBinding(profileId = profileId, type = WidgetType.MACRO_TRIGGER, primaryKeyCode = KeyEvent.KEYCODE_V, keyLabel = "V", xRatio = 0.76f, yRatio = 0.56f, radiusRatio = 0.048f, macroId = primaryMacroId, labelOverride = "DROP")
        )
        GameGenre.MOBA -> listOf(
            KeyBinding(profileId = profileId, type = WidgetType.WASD_STICK, primaryKeyCode = KeyEvent.KEYCODE_W, keyLabel = "WASD", xRatio = 0.16f, yRatio = 0.74f, radiusRatio = 0.115f, labelOverride = "MOVE"),
            KeyBinding(profileId = profileId, type = WidgetType.MOBA_SKILL_SHOT, primaryKeyCode = KeyEvent.KEYCODE_Q, keyLabel = "Q", xRatio = 0.74f, yRatio = 0.81f, radiusRatio = 0.056f, endXRatio = 0.86f, endYRatio = 0.22f, labelOverride = "SKILL 1"),
            KeyBinding(profileId = profileId, type = WidgetType.MOBA_SKILL_SHOT, primaryKeyCode = KeyEvent.KEYCODE_E, keyLabel = "E", xRatio = 0.79f, yRatio = 0.64f, radiusRatio = 0.056f, endXRatio = 0.86f, endYRatio = 0.22f, labelOverride = "SKILL 2"),
            KeyBinding(profileId = profileId, type = WidgetType.MOBA_SKILL_SHOT, primaryKeyCode = KeyEvent.KEYCODE_R, keyLabel = "R", xRatio = 0.89f, yRatio = 0.52f, radiusRatio = 0.062f, endXRatio = 0.86f, endYRatio = 0.22f, labelOverride = "ULT"),
            KeyBinding(profileId = profileId, type = WidgetType.TURBO_FIRE, primaryKeyCode = KeyEvent.KEYCODE_SPACE, keyLabel = "SPACE", xRatio = 0.89f, yRatio = 0.78f, radiusRatio = 0.068f, turboCps = 12, labelOverride = "ATK"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_F, keyLabel = "F", xRatio = 0.65f, yRatio = 0.85f, radiusRatio = 0.048f, labelOverride = "FLASH"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_B, keyLabel = "B", xRatio = 0.56f, yRatio = 0.86f, radiusRatio = 0.046f, labelOverride = "RECALL")
        )
        GameGenre.FIGHTING -> listOf(
            KeyBinding(profileId = profileId, type = WidgetType.WASD_STICK, primaryKeyCode = KeyEvent.KEYCODE_W, keyLabel = "WASD", xRatio = 0.18f, yRatio = 0.70f, radiusRatio = 0.115f, labelOverride = "D-PAD"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_J, keyLabel = "J", xRatio = 0.74f, yRatio = 0.73f, radiusRatio = 0.055f, labelOverride = "LIGHT"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_K, keyLabel = "K", xRatio = 0.84f, yRatio = 0.72f, radiusRatio = 0.055f, labelOverride = "KICK"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_I, keyLabel = "I", xRatio = 0.80f, yRatio = 0.56f, radiusRatio = 0.055f, labelOverride = "HEAVY"),
            KeyBinding(profileId = profileId, type = WidgetType.HOLD, primaryKeyCode = KeyEvent.KEYCODE_L, keyLabel = "L", xRatio = 0.90f, yRatio = 0.60f, radiusRatio = 0.055f, labelOverride = "GUARD"),
            KeyBinding(profileId = profileId, type = WidgetType.MACRO_TRIGGER, primaryKeyCode = KeyEvent.KEYCODE_U, keyLabel = "U", xRatio = 0.72f, yRatio = 0.52f, radiusRatio = 0.056f, macroId = primaryMacroId, labelOverride = "EX DP"),
            KeyBinding(profileId = profileId, type = WidgetType.MACRO_TRIGGER, primaryKeyCode = KeyEvent.KEYCODE_O, keyLabel = "O", xRatio = 0.88f, yRatio = 0.43f, radiusRatio = 0.056f, macroId = secondaryMacroId, labelOverride = "COMBO")
        )
        GameGenre.RACING -> listOf(
            KeyBinding(profileId = profileId, type = WidgetType.RACING_STEER, primaryKeyCode = KeyEvent.KEYCODE_A, keyLabel = "A / D", secondaryKeyLeft = KeyEvent.KEYCODE_A, secondaryKeyRight = KeyEvent.KEYCODE_D, xRatio = 0.22f, yRatio = 0.72f, radiusRatio = 0.135f, labelOverride = "STEER"),
            KeyBinding(profileId = profileId, type = WidgetType.HOLD, primaryKeyCode = KeyEvent.KEYCODE_W, keyLabel = "W", xRatio = 0.88f, yRatio = 0.72f, radiusRatio = 0.072f, labelOverride = "GAS"),
            KeyBinding(profileId = profileId, type = WidgetType.HOLD, primaryKeyCode = KeyEvent.KEYCODE_S, keyLabel = "S", xRatio = 0.76f, yRatio = 0.78f, radiusRatio = 0.062f, labelOverride = "BRAKE"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_SPACE, keyLabel = "SPACE", xRatio = 0.87f, yRatio = 0.48f, radiusRatio = 0.058f, labelOverride = "NITRO"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_SHIFT_LEFT, keyLabel = "SHIFT", xRatio = 0.75f, yRatio = 0.53f, radiusRatio = 0.048f, labelOverride = "SHIFT+")
        )
        GameGenre.CUSTOM -> listOf(
            KeyBinding(profileId = profileId, type = WidgetType.WASD_STICK, primaryKeyCode = KeyEvent.KEYCODE_W, keyLabel = "WASD", xRatio = 0.18f, yRatio = 0.72f, radiusRatio = 0.11f, labelOverride = "MOVE"),
            KeyBinding(profileId = profileId, type = WidgetType.TAP, primaryKeyCode = KeyEvent.KEYCODE_SPACE, keyLabel = "SPACE", xRatio = 0.84f, yRatio = 0.72f, radiusRatio = 0.06f, labelOverride = "ACTION")
        )
    }
}
