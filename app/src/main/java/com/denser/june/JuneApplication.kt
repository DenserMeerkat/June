package com.denser.june

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.denser.june.billing.initializePurchases
import com.denser.june.core.data.trash.BinCleanupWorker
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.trash.BinPurgeManager
import com.denser.june.di.flavorModule
import com.denser.june.di.juneModules
import com.denser.june.notification.NotificationsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import kotlin.time.Duration.Companion.milliseconds

class JuneApplication : Application(), ImageLoaderFactory {
    private val binPurgeManager: BinPurgeManager by inject()
    private val journalPrefs: JournalPreferences by inject()
    private val imageLoader: ImageLoader by inject()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(): ImageLoader = imageLoader

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger()
            androidContext(this@JuneApplication)
            modules(juneModules, flavorModule)
        }

        initializePurchases(this)

        NotificationsHelper(this).createNotificationChannel()
        cleanupStorage()
    }

    private fun cleanupStorage() {
        appScope.launch {
            try {
                delay(3000L.milliseconds)
                binPurgeManager.purgeExpiredEntries()
                binPurgeManager.cleanupOrphanedLocalStorage(migrateLegacy = true)
                BinCleanupWorker.syncSchedule(applicationContext, journalPrefs.binRetention().first())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
