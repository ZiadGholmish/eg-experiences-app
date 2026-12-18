package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.BookingFixtures.held
import eg.seero.feature.booking.data.BookingFixtures.heldBooking
import eg.seero.feature.booking.data.BookingFixtures.saturdays
import eg.seero.feature.booking.data.BookingFixtures.trip
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.AppliedPromoDto
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A shared link's promo code on the date + party step (MPC-M1): placed with the hold, never at the cost of the seats. */
class BookingPromoTest {
    private fun loaded() =
        FakeBookingRepository(
            tripBySlug = { AppResult.Success(trip()) },
            departuresFor = { AppResult.Success(saturdays()) },
        )

    private fun BookingViewModel.fillGuest() {
        setGuestName("ندى حسن")
        setGuestPhone("010 1234 5678")
    }

    private val priced =
        held().copy(
            total = MoneyDto(700, "EGP"),
            listTotal = MoneyDto(900, "EGP"),
            promo = AppliedPromoDto("SUMMER25", MoneyDto(200, "EGP")),
        )

    @Test
    fun `the link's code is placed with the hold - and the held seats open priced with it`() =
        runViewModelTest {
            val repo = loaded().apply { placeHold = { AppResult.Success(priced) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(), promoCode = "SUMMER25")
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertEquals("SUMMER25", repo.holdRequests.single().promoCode)
            val route = assertNotNull(vm.uiState.value.held)
            assertEquals(700, route.totalAmount)
            assertEquals(900, route.listTotalAmount)
            assertEquals("SUMMER25", route.promoCode)
            assertEquals(200, route.promoDiscountAmount)
            assertEquals("dep-1", route.departureId)
            assertEquals(2, route.partySize)
            assertNull(route.offeredPromoCode)
        }

    @Test
    fun `the hold is stored with its departure - so reopened it can still price a code`() =
        runViewModelTest {
            val store = FakeActiveHoldStore()
            val repo = loaded().apply { placeHold = { AppResult.Success(held()) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            val stored = assertNotNull(store.hold.value)
            assertEquals("dep-1", stored.departureId)
            assertEquals("dep-1", reopenedHold(stored, heldBooking(), stored.holdExpiresAt).departureId)
        }

    @Test
    fun `a code the hold refuses costs no seats - held again without it - and the checkout says why`() =
        runViewModelTest {
            val repo =
                loaded().apply {
                    placeHold = { request ->
                        if (request.promoCode != null) {
                            AppResult.Failure(AppError.Api(ApiErrorCodes.CONFLICT, "expired", 409, reason = ApiErrorReasons.PROMO_EXPIRED))
                        } else {
                            AppResult.Success(held())
                        }
                    }
                }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(), promoCode = "OLD10")
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertEquals(listOf("OLD10", null), repo.holdRequests.map { it.promoCode })
            val route = assertNotNull(vm.uiState.value.held)
            assertEquals("OLD10", route.offeredPromoCode)
            assertEquals(ApiErrorReasons.PROMO_EXPIRED, route.offeredPromoRefusal)
            assertNull(vm.uiState.value.holdError)

            // A later hold from this screen (the first one over) does not try the refused code again.
            repo.heldBooking = { _, _ -> AppResult.Success(heldBooking(status = "EXPIRED")) }
            vm.onHeldHandled()
            vm.placeHold()
            advanceUntilIdle()
            assertNull(repo.holdRequests.last().promoCode)
        }

    @Test
    fun `a hold handed back instead of placed takes the link's code to the checkout`() =
        runViewModelTest {
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking()) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored), promoCode = "SUMMER25")
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            val route = assertNotNull(vm.uiState.value.held)
            assertEquals("SUMMER25", route.offeredPromoCode)
            // Stored by an older version and read from an older server (no departure either way): the checkout cannot price it.
            assertNull(route.departureId)
        }

    @Test
    fun `a hold reopened from a read takes the booking's departure - so one placed on any install can price a code`() {
        // MPC-M2: `Booking.departureId` (MPC-B2) wins; the stored one stands in only for an older server's read.
        val elsewhere = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
        assertEquals("dep-7", reopenedHold(elsewhere, heldBooking(departureId = "dep-7"), elsewhere.holdExpiresAt).departureId)
        val here = elsewhere.copy(departureId = "dep-1")
        assertEquals("dep-7", reopenedHold(here, heldBooking(departureId = "dep-7"), here.holdExpiresAt).departureId)
        assertEquals("dep-1", reopenedHold(here, heldBooking(), here.holdExpiresAt).departureId)
    }

    @Test
    fun `a hold from another install handed back takes the link's code to a checkout that can price it`() =
        runViewModelTest {
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking(departureId = "dep-1")) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored), promoCode = "SUMMER25")
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            val route = assertNotNull(vm.uiState.value.held)
            assertEquals("SUMMER25", route.offeredPromoCode)
            assertEquals("dep-1", route.departureId)
        }

    @Test
    fun `a link's code the handed-back hold is already priced with is not offered again`() =
        runViewModelTest {
            // MPC-B2 review #3: previewing the hold's own code as its account answers PROMO_ALREADY_USED; Booking.promo says it.
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val booking =
                heldBooking(
                    departureId = "dep-1",
                    total = MoneyDto(700, "EGP"),
                    listTotal = MoneyDto(900, "EGP"),
                    promo = AppliedPromoDto("SUMMER25", MoneyDto(200, "EGP")),
                )
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(booking) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored), promoCode = "summer25")
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            val route = assertNotNull(vm.uiState.value.held)
            assertNull(route.offeredPromoCode)
            assertEquals("SUMMER25", route.promoCode)
        }
}
