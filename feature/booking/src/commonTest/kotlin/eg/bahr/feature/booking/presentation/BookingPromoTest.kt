package eg.bahr.feature.booking.presentation

import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.datastore.StoredHold
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.ApiErrorReasons
import eg.bahr.core.network.MoneyDto
import eg.bahr.core.testing.runViewModelTest
import eg.bahr.feature.booking.data.BookingFixtures.SLUG
import eg.bahr.feature.booking.data.BookingFixtures.held
import eg.bahr.feature.booking.data.BookingFixtures.heldBooking
import eg.bahr.feature.booking.data.BookingFixtures.saturdays
import eg.bahr.feature.booking.data.BookingFixtures.trip
import eg.bahr.feature.booking.data.FakeActiveHoldStore
import eg.bahr.feature.booking.data.FakeBookingRepository
import eg.bahr.feature.booking.model.AppliedPromoDto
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
            // Stored by an older version (no departure): the checkout cannot price it, so does not offer it.
            assertNull(route.departureId)
        }
}
