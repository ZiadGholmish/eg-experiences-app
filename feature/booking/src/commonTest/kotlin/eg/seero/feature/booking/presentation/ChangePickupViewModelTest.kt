package eg.seero.feature.booking.presentation

import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.data.PickupFixtures
import eg.seero.feature.booking.data.PickupFixtures.NASR_CITY
import eg.seero.feature.booking.data.PickupFixtures.TAHRIR
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.DeparturePickupTimeDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * "Change pickup" on a booking's details (MK-M1, `changeMyBookingPickup`): offered while the trip has another pickup and
 * the booking's date is open, the answer replacing the ticket, and the server's "too late" taking the offer away.
 */
class ChangePickupViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val atTahrir = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card").copy(pickup = TAHRIR)
    private val atNasrCity = atTahrir.copy(pickup = NASR_CITY)

    private fun repository(
        booking: BookingDto = atTahrir,
        trip: () -> AppResult<BookingTripDto> = { AppResult.Success(PickupFixtures.twoPickups()) },
        change: suspend (String, String) -> AppResult<BookingDto> = { _, _ -> AppResult.Success(atNasrCity) },
    ) = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }, tripBySlug = { trip() }, changePickup = change)

    private fun details(
        repository: FakeBookingRepository,
        connectivity: Connectivity = Connectivity.AlwaysOnline,
    ) = BookingConfirmedViewModel(ref, repository, offersCancel = true, connectivity = connectivity)

    @Test
    fun `the details offer the trip's pickups with their times on the booking's date`() =
        runViewModelTest {
            val vm = details(repository())
            advanceUntilIdle()

            val choices = assertNotNull(vm.uiState.value.pickupChoices)
            assertEquals(listOf(TAHRIR.id, NASR_CITY.id), choices.map { it.id })
            assertEquals(listOf("05:00", "05:30"), choices.map { it.time })
        }

    @Test
    fun `no offer with one pickup - on a closed date - or right after paying`() =
        runViewModelTest {
            val one = details(repository(trip = { AppResult.Success(PickupFixtures.onePickup()) }))
            advanceUntilIdle()
            assertNull(one.uiState.value.pickupChoices)

            val closedTrip =
                PickupFixtures.twoPickups().let { t ->
                    t.copy(
                        dates =
                            t.dates.map {
                                it.copy(bookable = false, unavailableReason = "CLOSED")
                            },
                    )
                }
            val closed = details(repository(trip = { AppResult.Success(closedTrip) }))
            advanceUntilIdle()
            assertNull(closed.uiState.value.pickupChoices)

            val repo = repository()
            val paid = BookingConfirmedViewModel(ref, repo, offersCancel = false)
            advanceUntilIdle()
            assertNull(paid.uiState.value.pickupChoices)
        }

    @Test
    fun `a sold-out date still lets the pickup change`() =
        runViewModelTest {
            val full =
                PickupFixtures.twoPickups().let { t ->
                    t.copy(dates = t.dates.map { it.copy(bookable = false, soldOut = true, unavailableReason = "SOLD_OUT") })
                }
            val vm = details(repository(trip = { AppResult.Success(full) }))
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.pickupChoices)
        }

    @Test
    fun `two buses on one date - the booking's own is found by its pickup time`() {
        // Review #2: a morning and an evening bus on 10 Oct; the booking boards the evening one at Nasr City, 17:30.
        val trip = PickupFixtures.twoPickups()
        val morning = trip.dates.first()
        val evening =
            morning.copy(
                id = "dep-evening",
                departTime = "17:00",
                pickupTimes = listOf(DeparturePickupTimeDto(TAHRIR.id, "17:00"), DeparturePickupTimeDto(NASR_CITY.id, "17:30")),
            )
        val twoBuses = trip.copy(dates = listOf(morning, evening) + trip.dates.drop(1))

        val choices = assertNotNull(twoBuses.pickupChoicesFor(atNasrCity.copy(pickup = NASR_CITY.copy(timeLocal = "17:30"))))
        assertEquals(listOf("17:00", "17:30"), choices.map { it.time })
        assertEquals(listOf("05:00", "05:30"), twoBuses.pickupChoicesFor(atNasrCity)?.map { it.time })
        // A time neither bus has: no change offered rather than another bus's times.
        assertNull(twoBuses.pickupChoicesFor(atNasrCity.copy(pickup = NASR_CITY.copy(timeLocal = "09:10"))))
        // Two buses alike at that stop: not certain which, no change offered.
        val alike = twoBuses.copy(dates = listOf(morning, evening.copy(pickupTimes = morning.pickupTimes)))
        assertNull(alike.pickupChoicesFor(atNasrCity))
    }

    @Test
    fun `two buses alike at the booking's stop - its own is the departure it names`() {
        // MPC-M2: Booking.departureId tells them apart where the times cannot.
        val trip = PickupFixtures.twoPickups()
        val morning = trip.dates.first()
        val second = morning.copy(id = "dep-second", departTime = "05:00")
        val twoBuses = trip.copy(dates = listOf(morning, second) + trip.dates.drop(1))

        assertNull(twoBuses.pickupChoicesFor(atNasrCity))
        assertEquals(listOf("05:00", "05:30"), twoBuses.pickupChoicesFor(atNasrCity.copy(departureId = "dep-second"))?.map { it.time })
        // Named, but not among the trip's dates (gone, or another trip's): no change offered, never a guess by time.
        assertNull(twoBuses.pickupChoicesFor(atNasrCity.copy(departureId = "dep-gone")))
        // The id wins over a time that would have matched another bus.
        val evening =
            morning.copy(
                id = "dep-evening",
                departTime = "17:00",
                pickupTimes = listOf(DeparturePickupTimeDto(TAHRIR.id, "17:00"), DeparturePickupTimeDto(NASR_CITY.id, "17:30")),
            )
        val morningAndEvening = trip.copy(dates = listOf(morning, evening) + trip.dates.drop(1))
        assertEquals(
            listOf("17:00", "17:30"),
            morningAndEvening.pickupChoicesFor(atNasrCity.copy(departureId = "dep-evening"))?.map { it.time },
        )
    }

    @Test
    fun `opened cold offline - a booking at a later stop shows the change disabled - one at the first shows none`() =
        runViewModelTest {
            // Review #4: offline, the trip cannot be read; position > 0 proves the trip has another stop.
            val offline = FakeConnectivity(online = false)
            val keptAt = Instant.parse("2026-10-05T10:00:00Z")
            val later =
                details(
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        keptBooking = { KeptBooking(atNasrCity, keptAt) },
                    ),
                    offline,
                )
            advanceUntilIdle()
            assertTrue(later.uiState.value.pickupOffered)
            later.openPickupChange()
            assertNull(later.uiState.value.pickupSheet)

            val first =
                details(
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        keptBooking = { KeptBooking(atTahrir, keptAt) },
                    ),
                    offline,
                )
            advanceUntilIdle()
            assertFalse(first.uiState.value.pickupOffered)
        }

    @Test
    fun `a change replaces the ticket with the server's answer`() =
        runViewModelTest {
            val repo = repository()
            val vm = details(repo)
            advanceUntilIdle()

            vm.openPickupChange()
            assertEquals(
                TAHRIR.id,
                vm.uiState.value.pickupSheet
                    ?.selectedId,
            )
            // The booking's own pickup again sends nothing.
            vm.confirmPickupChange()
            assertTrue(repo.pickupChanges.isEmpty())

            vm.selectSheetPickup(NASR_CITY.id)
            vm.confirmPickupChange()
            advanceUntilIdle()

            assertEquals(listOf(ref to NASR_CITY.id), repo.pickupChanges)
            assertEquals(
                NASR_CITY,
                vm.uiState.value.booking
                    ?.pickup,
            )
            assertNull(vm.uiState.value.pickupSheet)
        }

    @Test
    fun `too late - said in the sheet and no longer offered`() =
        runViewModelTest {
            val closed =
                AppError.Api(
                    ApiErrorCodes.CONFLICT,
                    message = null,
                    httpStatus = 409,
                    reason = ApiErrorReasons.PICKUP_CHANGE_CLOSED,
                )
            val vm = details(repository(change = { _, _ -> AppResult.Failure(closed) }))
            advanceUntilIdle()

            vm.openPickupChange()
            vm.selectSheetPickup(NASR_CITY.id)
            vm.confirmPickupChange()
            advanceUntilIdle()

            assertEquals(
                PickupProblem.Closed,
                vm.uiState.value.pickupSheet
                    ?.problem,
            )
            assertNull(vm.uiState.value.pickupChoices)
            assertEquals(
                TAHRIR,
                vm.uiState.value.booking
                    ?.pickup,
            )
            vm.dismissPickupChange()
            assertNull(vm.uiState.value.pickupSheet)
        }

    @Test
    fun `a pickup taken off meanwhile reads the choices again`() =
        runViewModelTest {
            val gone =
                AppError.Api(
                    ApiErrorCodes.VALIDATION_FAILED,
                    message = null,
                    httpStatus = 400,
                    reason = ApiErrorReasons.PICKUP_UNKNOWN,
                )
            var reads = 0
            val repo =
                repository(
                    trip = {
                        reads++
                        val t = PickupFixtures.twoPickups()
                        AppResult.Success(if (reads == 1) t else t.copy(pickups = listOf(TAHRIR, NASR_CITY.copy(id = "pk-maadi"))))
                    },
                    change = { _, _ -> AppResult.Failure(gone) },
                )
            val vm = details(repo)
            advanceUntilIdle()

            vm.openPickupChange()
            vm.selectSheetPickup(NASR_CITY.id)
            vm.confirmPickupChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.pickupSheet)
            assertEquals(PickupProblem.Gone, sheet.problem)
            assertEquals(listOf(TAHRIR.id, "pk-maadi"), sheet.choices.map { it.id })
            // The refused pick is gone: back on the booking's own.
            assertEquals(TAHRIR.id, sheet.selectedId)
        }

    @Test
    fun `any other failure is said and the same change can be sent again`() =
        runViewModelTest {
            var fail = true
            val repo = repository(change = { _, _ -> if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(atNasrCity) })
            val vm = details(repo)
            advanceUntilIdle()

            vm.openPickupChange()
            vm.selectSheetPickup(NASR_CITY.id)
            vm.confirmPickupChange()
            advanceUntilIdle()
            assertIs<PickupProblem.Failed>(
                vm.uiState.value.pickupSheet
                    ?.problem,
            )

            fail = false
            vm.confirmPickupChange()
            advanceUntilIdle()
            assertEquals(
                NASR_CITY,
                vm.uiState.value.booking
                    ?.pickup,
            )
        }

    @Test
    fun `offline the sheet does not open`() =
        runViewModelTest {
            val offline =
                object : Connectivity {
                    override val online: StateFlow<Boolean> = MutableStateFlow(false)
                }
            val vm = details(repository(), offline)
            advanceUntilIdle()

            vm.openPickupChange()
            assertNull(vm.uiState.value.pickupSheet)
        }
}
