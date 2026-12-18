package eg.seero.feature.settings.di

import eg.seero.core.network.ApiConfig
import eg.seero.core.network.version.appPlatform
import eg.seero.feature.settings.data.AppConfigApiService
import eg.seero.feature.settings.data.AppUpdateController
import eg.seero.feature.settings.data.DefaultPublicProfileRepository
import eg.seero.feature.settings.data.DefaultSettingsRepository
import eg.seero.feature.settings.data.ProfileApiService
import eg.seero.feature.settings.data.PublicProfileApiService
import eg.seero.feature.settings.data.PublicProfileRepository
import eg.seero.feature.settings.data.SettingsRepository
import eg.seero.feature.settings.navigation.AppUpdates
import eg.seero.feature.settings.presentation.AppUpdateViewModel
import eg.seero.feature.settings.presentation.EditPersonalInfoViewModel
import eg.seero.feature.settings.presentation.ProfileViewModel
import eg.seero.feature.settings.presentation.PublicProfileSettingsViewModel
import eg.seero.feature.settings.presentation.TravellerProfileViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * Profile (the Settings tab before M3-M0b) and Edit personal info. `AppSettingsStore`, `AuthSession`,
 * the `HttpClient` and `AppErrorController` come from the core and app modules. MP-M2: a traveller's public profile and
 * Account → Public profile. MU-M1: the app update (the server's versions, the forced screen and the offered banner).
 */
val settingsModule =
    module {
        single { ProfileApiService(get()) }
        single<SettingsRepository> { DefaultSettingsRepository(get(), get(), get()) }
        viewModel { ProfileViewModel(get(), get()) }
        viewModel { EditPersonalInfoViewModel(get()) }
        single { PublicProfileApiService(get()) }
        single<PublicProfileRepository> { DefaultPublicProfileRepository(get()) }
        viewModel { (publicId: String) -> TravellerProfileViewModel(publicId, get()) }
        viewModel { PublicProfileSettingsViewModel(get(), get()) }
        // The app update (MU-M1): one state for the whole app, on a scope of its own (it outlives every screen).
        single { AppConfigApiService(get()) }
        single {
            AppUpdateController(
                api = get<AppConfigApiService>(),
                signal = get(),
                offers = get(),
                appVersion = get<ApiConfig>().appVersion,
                platform = appPlatform,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            )
        } binds arrayOf(AppUpdates::class)
        viewModel { AppUpdateViewModel(get()) }
    }
