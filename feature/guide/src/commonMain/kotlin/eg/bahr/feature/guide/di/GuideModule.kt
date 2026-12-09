package eg.bahr.feature.guide.di

import eg.bahr.feature.guide.data.DefaultGuideRepository
import eg.bahr.feature.guide.data.GuideApiService
import eg.bahr.feature.guide.data.GuideRepository
import eg.bahr.feature.guide.data.GuideSignOut
import eg.bahr.feature.guide.presentation.GuideDaysViewModel
import eg.bahr.feature.guide.presentation.GuideFormViewModel
import eg.bahr.feature.guide.presentation.GuideViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Work as a trip guide (MG-M1). The `HttpClient` and `AuthSession` come from core:network's module. */
val guideModule =
    module {
        single { GuideApiService(get()) }
        single<GuideRepository> { DefaultGuideRepository(get(), get()) }
        single<GuideSessionCleanup> { GuideSignOut(get(), get()) }
        viewModel { GuideViewModel(get()) }
        viewModel { GuideFormViewModel(get()) }
        viewModel { GuideDaysViewModel(get()) }
    }
