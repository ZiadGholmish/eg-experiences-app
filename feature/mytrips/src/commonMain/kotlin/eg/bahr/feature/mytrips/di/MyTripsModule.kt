package eg.bahr.feature.mytrips.di

import eg.bahr.feature.mytrips.data.DefaultMyTripsRepository
import eg.bahr.feature.mytrips.data.MyTripsApiService
import eg.bahr.feature.mytrips.data.MyTripsRepository
import eg.bahr.feature.mytrips.data.TicketPrefetcher
import eg.bahr.feature.mytrips.data.TicketsAtLaunch
import eg.bahr.feature.mytrips.presentation.MyTripsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * My trips. `AuthSession` from core:network; `WaitlistMemory` and `TripCardCache` from
 * core:catalog; the bookings kept for offline use (MO-M1) and their boarding codes (MO-M2) from core:database.
 */
val myTripsModule =
    module {
        single { MyTripsApiService(get()) }
        single<MyTripsRepository> {
            DefaultMyTripsRepository(get(), get(), get(), get(), store = get())
        }
        // The codes fetched ahead (MO-M2) run on a scope of their own, so leaving the tab does not stop a pass half-way.
        single { TicketPrefetcher(get(), get(), tickets = get(), scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
        // Started by :composeApp at launch: the week's codes before My trips is ever opened.
        single<UpcomingTicketsSync> { TicketsAtLaunch(get(), get(), get()) }
        viewModel { MyTripsViewModel(get(), tickets = get<TicketPrefetcher>()) }
    }
