package com.denser.june.core.di

import com.denser.june.core.data.trash.BinCleanupWorker
import com.denser.june.core.data.backup.AutoBackupNotificationHelper
import com.denser.june.core.data.backup.ExportImpl
import com.denser.june.core.data.backup.MarkdownImportImpl
import com.denser.june.core.data.backup.RestoreImpl
import com.denser.june.core.data.backup.SettingsBackupRepoImpl
import com.denser.june.core.data.backup.WorkManagerAutoBackupScheduler
import com.denser.june.core.data.importers.AppImportImpl
import com.denser.june.core.data.preferences.AutoBackupPreferencesImpl
import com.denser.june.core.domain.trash.BinPurgeManager
import com.denser.june.core.domain.backup.AutoBackupManager
import com.denser.june.core.domain.backup.AutoBackupScheduler
import com.denser.june.core.domain.backup.BackupCoordinator
import com.denser.june.core.domain.backup.MarkdownImportRepo
import com.denser.june.core.domain.backup.SettingsBackupRepo
import com.denser.june.core.domain.importers.AppImportRepo
import com.denser.june.core.data.database.DatabaseFactory
import com.denser.june.core.data.database.journal.JournalDatabase
import com.denser.june.core.data.datastore.DatastoreFactory
import com.denser.june.core.data.preferences.JournalPreferencesImpl
import com.denser.june.core.data.preferences.PrivacyPreferencesImpl
import com.denser.june.core.data.preferences.SyncPreferencesImpl
import com.denser.june.core.data.preferences.ThemePreferencesImpl
import com.denser.june.core.data.remote.SongLinkScraper
import com.denser.june.core.data.remote.SpotifyScraper
import com.denser.june.core.data.remote.DeezerFetcher
import com.denser.june.core.data.remote.ItunesFetcher
import com.denser.june.core.data.repository.JournalRepositoryImpl
import com.denser.june.core.data.repository.SongRepositoryImpl
import com.denser.june.core.data.sync.WebDAVProvider
import com.denser.june.core.domain.reminder.ReminderScheduler
import com.denser.june.core.data.reminder.ReminderSchedulerImpl
import com.denser.june.core.domain.backup.ExportRepo
import com.denser.june.core.domain.backup.RestoreRepo
import com.denser.june.core.domain.sync.SyncGate
import com.denser.june.core.domain.preferences.AutoBackupPreferences
import com.denser.june.core.domain.preferences.EmojiPreferences
import com.denser.june.core.domain.preferences.FontPreferences
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.core.domain.preferences.SyncPreferences
import com.denser.june.core.domain.preferences.ThemePreferences
import com.denser.june.core.data.preferences.EmojiPreferencesImpl
import com.denser.june.core.data.preferences.FontPreferencesImpl
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.domain.repository.SongRepository
import com.denser.june.core.domain.sync.CloudProvider
import com.denser.june.core.domain.sync.SyncHashCache
import com.denser.june.core.domain.sync.SyncManager
import java.io.File
import okhttp3.OkHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import android.content.Context
import com.denser.june.core.data.remote.InternetInterceptor
import com.denser.june.core.data.remote.RateLimitRetryInterceptor
import org.koin.dsl.bind
import org.koin.dsl.module

val coreModule = module {
    singleOf(::DatabaseFactory)
    singleOf(::DatastoreFactory)
    single { get<DatabaseFactory>().createJournalDatabase().build() }
    single { get<JournalDatabase>().journalDao() }
    single { get<JournalDatabase>().songLibraryDao() }

    singleOf(::SyncGate)
    singleOf(::ExportImpl).bind<ExportRepo>()
    singleOf(::RestoreImpl).bind<RestoreRepo>()
    singleOf(::SettingsBackupRepoImpl).bind<SettingsBackupRepo>()
    single { BackupCoordinator(get(), get(), get(named("ApplicationScope"))) }
    singleOf(::MarkdownImportImpl).bind<MarkdownImportRepo>()
    singleOf(::AppImportImpl).bind<AppImportRepo>()

    singleOf(::JournalRepositoryImpl).bind<JournalRepository>()
    singleOf(::ReminderSchedulerImpl).bind<ReminderScheduler>()

    single(named("PreferencesDataStore")) { get<DatastoreFactory>().getPreferencesDataStore() }
    single { ThemePreferencesImpl(get(named("PreferencesDataStore"))) }.bind<ThemePreferences>()
    single { PrivacyPreferencesImpl(get(named("PreferencesDataStore"))) }.bind<PrivacyPreferences>()
    single { FontPreferencesImpl(get(named("PreferencesDataStore"))) }.bind<FontPreferences>()
    single { JournalPreferencesImpl(get(named("PreferencesDataStore"))) }.bind<JournalPreferences>()
    single { EmojiPreferencesImpl(get()) }.bind<EmojiPreferences>()
    single { AutoBackupPreferencesImpl(get(named("PreferencesDataStore"))) }.bind<AutoBackupPreferences>()
    singleOf(::AutoBackupNotificationHelper)
    singleOf(::WorkManagerAutoBackupScheduler).bind<AutoBackupScheduler>()
    singleOf(::AutoBackupManager)
    single {
        BinPurgeManager(
            journalRepo = get(),
            journalPrefs = get(),
            onCleanupStorage = { migrateLegacy ->
                BinCleanupWorker.cleanupOrphanedLocalStorage(
                    context = get(),
                    journalRepo = get(),
                    songRepo = get(),
                    migrateLegacy = migrateLegacy
                )
            }
        )
    }

    single {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequestsPerHost = 40
            maxRequests = 64
        }
        val connectionPool = okhttp3.ConnectionPool(
            maxIdleConnections = 32,
            keepAliveDuration = 5,
            java.util.concurrent.TimeUnit.MINUTES
        )
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(connectionPool)
            .addInterceptor(InternetInterceptor(get()))
            .addInterceptor(RateLimitRetryInterceptor())
            .build()
    }
    singleOf(::SongLinkScraper)
    singleOf(::SpotifyScraper)
    singleOf(::DeezerFetcher)
    singleOf(::ItunesFetcher)
    singleOf(::SongRepositoryImpl).bind<SongRepository>()

    single { SyncPreferencesImpl(get(named("PreferencesDataStore"))) }.bind<SyncPreferences>()
    single<CloudProvider>(named("WebDAV")) { WebDAVProvider(get(), get(), get()) }

    single(named("ApplicationScope")) { CoroutineScope(SupervisorJob() + Dispatchers.Main) }

    single<com.denser.june.core.domain.sync.SyncScheduler> {
        com.denser.june.core.data.sync.WorkManagerSyncScheduler(get())
    }

    single { SyncHashCache(File(get<Context>().filesDir, "sync")) }

    single {
        val context = get<Context>()
        val providers = mutableMapOf<String, CloudProvider>()
        providers["WebDAV"] = get<CloudProvider>(named("WebDAV"))
        
        getOrNull<CloudProvider>(named("GoogleDrive"))?.let {
            providers["GoogleDrive"] = it
        }
        
        SyncManager(
            journalRepo = get(),
            syncPrefs = get(),
            providers = providers,
            mediaDir = File(context.filesDir, "media"),
            syncScheduler = get(),
            applicationScope = get(named("ApplicationScope")),
            songLibraryDao = get(),
            songMediaDir = File(context.filesDir, "songs"),
            audioDir = File(context.filesDir, "audios"),
            tagMediaDir = File(context.filesDir, "tags/images"),
            syncHashCache = get(),
            syncGate = get(),
            journalPrefs = get(),
            binPurgeManager = get()
        )
    }
}
