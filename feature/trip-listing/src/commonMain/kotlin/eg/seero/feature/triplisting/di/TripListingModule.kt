package eg.seero.feature.triplisting.di

import eg.seero.core.network.auth.AuthSession
import eg.seero.feature.triplisting.data.DefaultTripListingRepository
import eg.seero.feature.triplisting.data.TripListingApiService
import eg.seero.feature.triplisting.data.TripListingRepository
import eg.seero.feature.triplisting.presentation.CategoryTripsViewModel
import eg.seero.feature.triplisting.presentation.CollectionViewModel
import eg.seero.feature.triplisting.presentation.LikedTripsViewModel
import eg.seero.feature.triplisting.presentation.SectionTripsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * The category page and a Home row's "See all". `GET /trips`, the card cache and the waiting-list memory come from
 * core:catalog's `catalogModule` (shared with Home, M4-M1c), which the app starts alongside this one.
 */
val tripListingModule =
    module {
        single { TripListingApiService(get()) }
        single<TripListingRepository> { DefaultTripListingRepository(get(), get(), get()) }
        viewModel { (category: String, title: String?) -> CategoryTripsViewModel(category, title, get(), get(), hearts = get()) }
        // Liked trips (MP-M1): the session decides between the sign-in card and the list.
        viewModel { LikedTripsViewModel(get(), get(), session = get<AuthSession>().state, hearts = get()) }
        viewModel { (sectionId: String, title: String?) -> SectionTripsViewModel(sectionId, title, get(), get(), hearts = get()) }
        // A campaign's page (MC-M1).
        viewModel { (slug: String, title: String?) -> CollectionViewModel(slug, title, get(), get(), hearts = get()) }
    }
