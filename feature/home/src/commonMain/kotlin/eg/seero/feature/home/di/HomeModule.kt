package eg.seero.feature.home.di

import eg.seero.feature.home.data.DefaultHomeRepository
import eg.seero.feature.home.data.HomeApiService
import eg.seero.feature.home.data.HomeRepository
import eg.seero.feature.home.presentation.TripListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Home. `GET /trips`, the card cache and the waiting-list memory come from core:catalog's
 * `catalogModule` (shared with the trip lists, M4-M1c), which the app starts alongside this one.
 */
val homeModule =
    module {
        single { HomeApiService(get()) }
        single<HomeRepository> { DefaultHomeRepository(get(), get(), get()) }
        // The app's error outlet: a failed pull to refresh says so there (MH-M2).
        viewModel { TripListViewModel(get(), get(), hearts = get(), errors = get()) }
    }
