package com.example

import android.app.Application
import com.example.data.db.KeymapperDatabase
import com.example.data.repository.KeymapperRepository
import com.example.engine.KeymapRuntimeEngine

class KeymapperApp : Application() {

    lateinit var repository: KeymapperRepository
        private set

    lateinit var runtimeEngine: KeymapRuntimeEngine
        private set

    override fun onCreate() {
        super.onCreate()
        val database = KeymapperDatabase.getInstance(this)
        repository = KeymapperRepository(this, database.keymapperDao())
        runtimeEngine = KeymapRuntimeEngine(repository)
    }
}
