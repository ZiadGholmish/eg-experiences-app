package eg.seero.feature.triplisting.presentation

import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.FixedClock
import eg.seero.core.testing.runViewModelTest
import eg.seero.core.testing.storedJoin
import eg.seero.feature.triplisting.data.FakeTripListingRepository
import eg.seero.feature.triplisting.data.TripFixtures.page
import eg.seero.feature.triplisting.data.TripFixtures.sectionPage
import eg.seero.feature.triplisting.data.TripFixtures.trip
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The "Waiting list" tag on list cards (M4-M5): every trip list reads the stored joins. When a card
 * shows the tag is core:catalog's `WaitlistTagsTest` (moved there, M4-M7); search's half is feature:search's
 * `WaitlistTagsSearchTest` (split from feature:trips, M3-M16).
 */
class WaitlistTagsTest {
    private val saturday = LocalDate.parse("2026-10-24")

    private fun card() = trip(1, nextDeparture = NextDepartureDto(date = saturday, seatsRemaining = 0, capacity = 18, soldOut = true))

    @Test
    fun `every list reads the stored joins`() =
        runViewModelTest {
            // Home's half (it also drops passed joins) is feature:home's `WaitlistTagsHomeTest` (M4-M1c).
            val store =
                FakeWaitlistJoinsStore(
                    listOf(
                        storedJoin(tripSlug = "trip-1"),
                        storedJoin(departureId = "old", tripSlug = "trip-2", date = "2026-10-03"),
                    ),
                )
            val memory = WaitlistMemory(store, FixedClock())
            val repository =
                FakeTripListingRepository(
                    listTrips = { page(listOf(card())) },
                    sectionTrips = { _, _ -> sectionPage(listOf(card())) },
                )

            val category = CategoryTripsViewModel("birds", null, repository, memory)
            val section = SectionTripsViewModel("s-1", null, repository, memory)
            advanceUntilIdle()

            listOf(
                category.uiState.value.waitlistTags,
                section.uiState.value.waitlistTags,
            ).forEach { assertTrue(it.shows(card())) }

            // A join forgotten elsewhere (the trip page saw seats open up) untags the cards.
            store.remove(setOf("dep-3"))
            advanceUntilIdle()
            assertFalse(
                category.uiState.value.waitlistTags
                    .shows(card()),
            )
        }
}
