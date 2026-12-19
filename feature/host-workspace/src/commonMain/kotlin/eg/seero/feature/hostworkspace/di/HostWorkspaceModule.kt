package eg.seero.feature.hostworkspace.di

import eg.seero.core.network.auth.HostHttpClient
import eg.seero.feature.hostworkspace.data.DefaultHostGuidesRepository
import eg.seero.feature.hostworkspace.data.DefaultHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.HostGuidesApiService
import eg.seero.feature.hostworkspace.data.HostGuidesRepository
import eg.seero.feature.hostworkspace.data.HostWorkspaceApiService
import eg.seero.feature.hostworkspace.data.HostWorkspaceRepository
import eg.seero.feature.hostworkspace.presentation.HostDepartureViewModel
import eg.seero.feature.hostworkspace.presentation.HostEarningsViewModel
import eg.seero.feature.hostworkspace.presentation.HostGuidesViewModel
import eg.seero.feature.hostworkspace.presentation.HostHomeViewModel
import eg.seero.feature.hostworkspace.presentation.HostScanViewModel
import eg.seero.feature.hostworkspace.presentation.HostSignInViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Host mode (M5-M1). `HostSession` and `HostHttpClient` come from core:network's module: host mode's own sign-in and
 * client, so nothing here ever sends the traveller's token (the unqualified `HttpClient` is the traveller's).
 */
val hostWorkspaceModule =
    module {
        single { HostWorkspaceApiService(get<HostHttpClient>().client) }
        single<HostWorkspaceRepository> { DefaultHostWorkspaceRepository(get(), get()) }
        // HG-M1: the guides of the host's dates, on the same host client.
        single { HostGuidesApiService(get<HostHttpClient>().client) }
        single<HostGuidesRepository> { DefaultHostGuidesRepository(get()) }
        viewModel { HostSignInViewModel(get()) }
        viewModel { HostHomeViewModel(get()) }
        viewModel { HostEarningsViewModel(get()) }
        viewModel { (departureId: String) -> HostDepartureViewModel(departureId, get()) }
        viewModel { (departureId: String) -> HostScanViewModel(departureId, get()) }
        viewModel { (departureId: String) -> HostGuidesViewModel(departureId, get(), get()) }
    }
