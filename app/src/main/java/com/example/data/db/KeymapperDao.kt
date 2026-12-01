package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KeymapperDao {

    @Query("SELECT * FROM profiles ORDER BY isActive DESC, updatedAt DESC")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE isActive = 1 LIMIT 1")
    fun observeActiveProfile(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: Long): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun countProfiles(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :profileId")
    suspend fun deleteProfile(profileId: Long)

    @Query("UPDATE profiles SET isActive = 0")
    suspend fun deactivateAllProfiles()

    @Query("UPDATE profiles SET isActive = 1, updatedAt = :now WHERE id = :profileId")
    suspend fun activateProfileById(profileId: Long, now: Long)

    @Transaction
    suspend fun setActiveProfile(profileId: Long) {
        deactivateAllProfiles()
        activateProfileById(profileId, System.currentTimeMillis())
    }

    // Bindings
    @Query("SELECT * FROM key_bindings WHERE profileId = :profileId ORDER BY id ASC")
    fun observeBindingsForProfile(profileId: Long): Flow<List<KeyBindingEntity>>

    @Query("SELECT * FROM key_bindings ORDER BY id ASC")
    fun observeAllBindings(): Flow<List<KeyBindingEntity>>

    @Query("SELECT * FROM key_bindings WHERE profileId = :profileId ORDER BY id ASC")
    suspend fun getBindingsForProfile(profileId: Long): List<KeyBindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBinding(binding: KeyBindingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBindings(bindings: List<KeyBindingEntity>)

    @Update
    suspend fun updateBinding(binding: KeyBindingEntity)

    @Query("DELETE FROM key_bindings WHERE id = :bindingId")
    suspend fun deleteBinding(bindingId: Long)

    // Macros
    @Query("SELECT * FROM macros ORDER BY id ASC")
    fun observeMacros(): Flow<List<MacroEntity>>

    @Query("SELECT * FROM macro_steps ORDER BY macroId ASC, orderIndex ASC")
    fun observeAllMacroSteps(): Flow<List<MacroStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMacro(macro: MacroEntity): Long

    @Update
    suspend fun updateMacro(macro: MacroEntity)

    @Query("DELETE FROM macros WHERE id = :macroId")
    suspend fun deleteMacro(macroId: Long)

    @Query("DELETE FROM macro_steps WHERE macroId = :macroId")
    suspend fun deleteStepsForMacro(macroId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMacroSteps(steps: List<MacroStepEntity>)

    @Transaction
    suspend fun upsertMacroWithSteps(macro: MacroEntity, steps: List<MacroStepEntity>): Long {
        val id = if (macro.id == 0L) {
            insertMacro(macro)
        } else {
            updateMacro(macro)
            macro.id
        }
        deleteStepsForMacro(id)
        if (steps.isNotEmpty()) {
            insertMacroSteps(
                steps.mapIndexed { idx, step ->
                    step.copy(id = 0L, macroId = id, orderIndex = idx)
                }
            )
        }
        return id
    }
}
