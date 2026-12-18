package eg.seero.feature.search.di

import eg.seero.feature.search.data.LastSearch
import eg.seero.feature.search.presentation.SearchTripsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Search. `GET /trips` (core:catalog's `TripListRepository`), `GET /hosts` (its `HostListRepository`, MV-M1), the card cache and the waiting-list memory come from
 * core:catalog's `catalogModule` (shared with Home, M4-M1c), and the recent searches from core:datastore's module;
 * the app starts both alongside this one.
 */
val searchModule =
    module {
        // One last search for the run of the app (M3-M0b): reopening search shows it again.
        single { LastSearch() }
        // A search link's text (MDL-M2), or none.
        viewModel { params -> SearchTripsViewModel(get(), get(), get(), get(), get(), hearts = get(), linkQuery = params.getOrNull()) }
    }
