package eg.seero.feature.guide.di

import eg.seero.feature.guide.data.DefaultGuideRepository
import eg.seero.feature.guide.data.DefaultGuideWorkRepository
import eg.seero.feature.guide.data.GuideApiService
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.data.GuideSignOut
import eg.seero.feature.guide.data.GuideWorkRepository
import eg.seero.feature.guide.presentation.GuideAssignmentsViewModel
import eg.seero.feature.guide.presentation.GuideDaysViewModel
import eg.seero.feature.guide.presentation.GuideDepartureViewModel
import eg.seero.feature.guide.presentation.GuideFormViewModel
import eg.seero.feature.guide.presentation.GuideScanViewModel
import eg.seero.feature.guide.presentation.GuideViewModel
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
