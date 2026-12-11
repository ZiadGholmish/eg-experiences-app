package eg.bahr.feature.guide.di

import eg.bahr.feature.guide.data.DefaultGuideRepository
import eg.bahr.feature.guide.data.DefaultGuideWorkRepository
import eg.bahr.feature.guide.data.GuideApiService
import eg.bahr.feature.guide.data.GuideRepository
import eg.bahr.feature.guide.data.GuideSignOut
import eg.bahr.feature.guide.data.GuideWorkRepository
import eg.bahr.feature.guide.presentation.GuideAssignmentsViewModel
import eg.bahr.feature.guide.presentation.GuideDaysViewModel
import eg.bahr.feature.guide.presentation.GuideDepartureViewModel
import eg.bahr.feature.guide.presentation.GuideFormViewModel
import eg.bahr.feature.guide.presentation.GuideScanViewModel
import eg.bahr.feature.guide.presentation.GuideViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Work as a trip guide (MG-M1) and guide mode (MG-M2). The `HttpClient` and `AuthSession` come from core:network's module. */
val guideModule =
    module {
        single { GuideApiService(get()) }
        single<GuideRepository> { DefaultGuideRepository(get(), get()) }
        single<GuideSessionCleanup> { GuideSignOut(get(), get()) }
        viewModel { GuideViewModel(get()) }
        viewModel { GuideFormViewModel(get()) }
        viewModel { GuideDaysViewModel(get()) }
        // Guide mode (MG-M2): on the traveller's own sign-in, so no client or session of its own (unlike host mode).
        single<GuideWorkRepository> { DefaultGuideWorkRepository(get(), get()) }
        viewModel { (focusId: String?) -> GuideAssignmentsViewModel(focusId, get()) }
        viewModel { (departureId: String) -> GuideDepartureViewModel(departureId, get()) }
        viewModel { (departureId: String) -> GuideScanViewModel(departureId, get()) }
    }
