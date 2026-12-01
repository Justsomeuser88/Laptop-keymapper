package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.GameGenre
import com.example.data.model.KeyBinding
import com.example.data.model.KeymapProfile
import com.example.data.model.MacroActionType
import com.example.data.model.MacroSequence
import com.example.data.model.MacroStep
import com.example.data.model.SteeringCurveType
import com.example.data.model.WidgetType

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val genre: String,
    val targetPackageName: String,
    val isActive: Boolean,
    val hudOpacity: Float,
    val showKeyLabels: Boolean,
    val mouseSensitivityX: Float,
    val mouseSensitivityY: Float,
    val recoilEnabled: Boolean,
    val recoilStrength: Float,
    val racingCurveType: String,
    val racingRampMs: Int,
    val racingReturnSpeed: Float,
    val sprintExtendFactor: Float,
    val mobaCastRadius: Float,
    val updatedAt: Long
)

@Entity(
    tableName = "key_bindings",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId")]
)
data class KeyBindingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: Long,
    val type: String,
    val primaryKeyCode: Int,
    val keyLabel: String,
    val secondaryKeyUp: Int,
    val secondaryKeyDown: Int,
    val secondaryKeyLeft: Int,
    val secondaryKeyRight: Int,
    val sprintKeyCode: Int,
    val cancelKeyCode: Int,
    val xRatio: Float,
    val yRatio: Float,
    val radiusRatio: Float,
    val endXRatio: Float,
    val endYRatio: Float,
    val turboCps: Int,
    val macroId: Long?,
    val sensitivityScale: Float,
    val labelOverride: String
)

@Entity(tableName = "macros")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val genre: String,
    val triggerKeyCode: Int,
    val triggerKeyLabel: String,
    val loopWhileHeld: Boolean,
    val humanizeJitterMs: Int
)

@Entity(
    tableName = "macro_steps",
    foreignKeys = [
        ForeignKey(
            entity = MacroEntity::class,
            parentColumns = ["id"],
            childColumns = ["macroId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("macroId")]
)
data class MacroStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val macroId: Long,
    val orderIndex: Int,
    val actionType: String,
    val label: String,
    val startXRatio: Float,
    val startYRatio: Float,
    val endXRatio: Float,
    val endYRatio: Float,
    val durationMs: Int,
    val delayAfterMs: Int
)

fun ProfileEntity.toDomain(): KeymapProfile = KeymapProfile(
    id = id,
    name = name,
    genre = runCatching { GameGenre.valueOf(genre) }.getOrDefault(GameGenre.CUSTOM),
    targetPackageName = targetPackageName,
    isActive = isActive,
    hudOpacity = hudOpacity,
    showKeyLabels = showKeyLabels,
    mouseSensitivityX = mouseSensitivityX,
    mouseSensitivityY = mouseSensitivityY,
    recoilEnabled = recoilEnabled,
    recoilStrength = recoilStrength,
    racingCurveType = runCatching { SteeringCurveType.valueOf(racingCurveType) }.getOrDefault(SteeringCurveType.PROGRESSIVE),
    racingRampMs = racingRampMs,
    racingReturnSpeed = racingReturnSpeed,
    sprintExtendFactor = sprintExtendFactor,
    mobaCastRadius = mobaCastRadius,
    updatedAt = updatedAt
)

fun KeymapProfile.toEntity(): ProfileEntity = ProfileEntity(
    id = id,
    name = name,
    genre = genre.name,
    targetPackageName = targetPackageName,
    isActive = isActive,
    hudOpacity = hudOpacity,
    showKeyLabels = showKeyLabels,
    mouseSensitivityX = mouseSensitivityX,
    mouseSensitivityY = mouseSensitivityY,
    recoilEnabled = recoilEnabled,
    recoilStrength = recoilStrength,
    racingCurveType = racingCurveType.name,
    racingRampMs = racingRampMs,
    racingReturnSpeed = racingReturnSpeed,
    sprintExtendFactor = sprintExtendFactor,
    mobaCastRadius = mobaCastRadius,
    updatedAt = updatedAt
)

fun KeyBindingEntity.toDomain(): KeyBinding = KeyBinding(
    id = id,
    profileId = profileId,
    type = runCatching { WidgetType.valueOf(type) }.getOrDefault(WidgetType.TAP),
    primaryKeyCode = primaryKeyCode,
    keyLabel = keyLabel,
    secondaryKeyUp = secondaryKeyUp,
    secondaryKeyDown = secondaryKeyDown,
    secondaryKeyLeft = secondaryKeyLeft,
    secondaryKeyRight = secondaryKeyRight,
    sprintKeyCode = sprintKeyCode,
    cancelKeyCode = cancelKeyCode,
    xRatio = xRatio,
    yRatio = yRatio,
    radiusRatio = radiusRatio,
    endXRatio = endXRatio,
    endYRatio = endYRatio,
    turboCps = turboCps,
    macroId = macroId,
    sensitivityScale = sensitivityScale,
    labelOverride = labelOverride
)

fun KeyBinding.toEntity(): KeyBindingEntity = KeyBindingEntity(
    id = id,
    profileId = profileId,
    type = type.name,
    primaryKeyCode = primaryKeyCode,
    keyLabel = keyLabel,
    secondaryKeyUp = secondaryKeyUp,
    secondaryKeyDown = secondaryKeyDown,
    secondaryKeyLeft = secondaryKeyLeft,
    secondaryKeyRight = secondaryKeyRight,
    sprintKeyCode = sprintKeyCode,
    cancelKeyCode = cancelKeyCode,
    xRatio = xRatio,
    yRatio = yRatio,
    radiusRatio = radiusRatio,
    endXRatio = endXRatio,
    endYRatio = endYRatio,
    turboCps = turboCps,
    macroId = macroId,
    sensitivityScale = sensitivityScale,
    labelOverride = labelOverride
)

fun MacroStepEntity.toDomain(): MacroStep = MacroStep(
    id = id,
    macroId = macroId,
    orderIndex = orderIndex,
    actionType = runCatching { MacroActionType.valueOf(actionType) }.getOrDefault(MacroActionType.TAP),
    label = label,
    startXRatio = startXRatio,
    startYRatio = startYRatio,
    endXRatio = endXRatio,
    endYRatio = endYRatio,
    durationMs = durationMs,
    delayAfterMs = delayAfterMs
)

fun MacroStep.toEntity(macroIdOverride: Long = macroId): MacroStepEntity = MacroStepEntity(
    id = id,
    macroId = macroIdOverride,
    orderIndex = orderIndex,
    actionType = actionType.name,
    label = label,
    startXRatio = startXRatio,
    startYRatio = startYRatio,
    endXRatio = endXRatio,
    endYRatio = endYRatio,
    durationMs = durationMs,
    delayAfterMs = delayAfterMs
)

fun MacroEntity.toDomain(steps: List<MacroStep>): MacroSequence = MacroSequence(
    id = id,
    name = name,
    genre = runCatching { GameGenre.valueOf(genre) }.getOrDefault(GameGenre.FIGHTING),
    triggerKeyCode = triggerKeyCode,
    triggerKeyLabel = triggerKeyLabel,
    loopWhileHeld = loopWhileHeld,
    humanizeJitterMs = humanizeJitterMs,
    steps = steps.sortedBy { it.orderIndex }
)

fun MacroSequence.toEntity(): MacroEntity = MacroEntity(
    id = id,
    name = name,
    genre = genre.name,
    triggerKeyCode = triggerKeyCode,
    triggerKeyLabel = triggerKeyLabel,
    loopWhileHeld = loopWhileHeld,
    humanizeJitterMs = humanizeJitterMs
)
