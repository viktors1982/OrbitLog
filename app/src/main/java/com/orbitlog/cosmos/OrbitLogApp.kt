package com.orbitlog.cosmos

import android.app.Application
import android.content.Context
import com.orbitlog.cosmos.data.local.OrbitLogDatabase
import com.orbitlog.cosmos.data.prefs.OrbitSettingsRepository
import com.orbitlog.cosmos.data.repository.OrbitRepository
import com.orbitlog.cosmos.service.WidgetRefreshWorker

class OrbitLogContainer(private val appContext: Context) {
    val database: OrbitLogDatabase by lazy { OrbitLogDatabase.create(appContext) }
    val settingsRepository: OrbitSettingsRepository by lazy { OrbitSettingsRepository(appContext) }
    val repository: OrbitRepository by lazy { OrbitRepository(appContext, database, settingsRepository) }
}

class OrbitLogApp : Application() {
    lateinit var container: OrbitLogContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = OrbitLogContainer(this)
        WidgetRefreshWorker.schedule(this)
    }
}
