package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.repository.RecoveryRepository
import com.example.domain.RootExtractor
import com.example.domain.ShizukuManager
import com.example.domain.StorageIntegrityChecker

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val shizukuManager: ShizukuManager = ShizukuManager(application)
    val rootExtractor: RootExtractor = RootExtractor(application)
    val storageChecker: StorageIntegrityChecker = StorageIntegrityChecker(
        context = application,
        shizukuManager = shizukuManager,
        rootExtractor = rootExtractor,
    )
    val repository: RecoveryRepository = RecoveryRepository(
        context = application,
        dao = database.downloadDao(),
        shizukuManager = shizukuManager,
        rootExtractor = rootExtractor,
        storageChecker = storageChecker,
    )
}

class XiaomiRecoveryApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizukuManager.register()
    }
}
