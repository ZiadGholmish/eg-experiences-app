package eg.seero.feature.map.di

import eg.seero.feature.map.data.DefaultTripMapRepository
import eg.seero.feature.map.data.TripMapApiService
import eg.seero.feature.map.data.TripMapRepository
import eg.seero.feature.map.presentation.TripMapViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val mapModule =
    module {
        single { TripMapApiService(get()) }
        single<TripMapRepository> { DefaultTripMapRepository(get()) }
        viewModel { TripMapViewModel(get()) }
    }
