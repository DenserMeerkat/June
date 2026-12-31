package com.denser.june.di

import android.content.Context
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import com.denser.june.MainVM
import com.denser.june.core.di.coreModule
import com.denser.june.core.domain.model.AppTheme
import com.denser.june.playback.PlaybackController
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.components.journal.JournalFeedStore
import com.denser.june.presentation.screens.home.journals.JournalsVM
import com.denser.june.presentation.screens.search.SearchVM
import com.denser.june.presentation.screens.editor.EditorVM
import com.denser.june.presentation.screens.home.tags.*
import com.denser.june.presentation.screens.settings.SettingsVM
import com.denser.june.presentation.screens.home.timeline.TimelineVM
import com.denser.june.presentation.screens.settings.screens.sync.SyncVM
import com.denser.june.presentation.screens.settings.screens.trash.*
import com.denser.june.presentation.screens.settings.screens.reminder.ReminderVM
import com.denser.june.presentation.screens.settings.screens.vault.VaultVM
import com.denser.june.presentation.screens.settings.screens.lock.LockSessionVM
import com.denser.june.presentation.utils.*
import org.koin.core.module.dsl.*
import org.koin.core.qualifier.named
import org.koin.dsl.module


val juneModules = module {
    includes(coreModule)

    single {
        val context = get<Context>()
        ImageLoader.Builder(context)
            .callFactory(get<OkHttpClient>())
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.02)
                    .build()
            }
            .build()
    }

    viewModel { params ->
        MainVM(
            initialAppTheme = params.getOrNull() ?: AppTheme(),
            get(), get(), get(), get(), get(), get()
        )
    }
    single { UpdateManager(get(), get(), get()) }
    single { StartupManager(get(), get(), get()) }
    singleOf(::ExternalIntentProcessor)
    singleOf(::LockSessionVM)
    single { PlaybackController(get(), get(named("ApplicationScope")), get()) }
    singleOf(::JournalFeedStore)
    viewModelOf(::SettingsVM)
    viewModel { params ->
        EditorVM(
            initialRoute = params.getOrNull(),
            context = get(),
            journalRepo = get(),
            journalPrefs = get(),
            songRepo = get(),
            navigator = get(),
            billingHandler = get(),
            playbackController = get()
        )
    }
    viewModelOf(::JournalsVM)
    viewModelOf(::SearchVM)
    viewModelOf(::TagsVM)
    viewModelOf(::TagDetailVM)
    viewModelOf(::TimelineVM)
    viewModelOf(::BinVM)
    viewModelOf(::BinPreferencesVM)
    viewModelOf(::VaultVM)
    viewModelOf(::SyncVM)
    viewModelOf(::ReminderVM)

    singleOf(::JuneNavigator)
    single<AppNavigator> { get<JuneNavigator>() }
}
