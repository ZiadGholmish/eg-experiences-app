package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.BookingFixtures.held
import eg.seero.feature.booking.data.BookingFixtures.heldBooking
import eg.seero.feature.booking.data.BookingFixtures.saturdays
import eg.seero.feature.booking.data.BookingFixtures.trip
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.NOTE_MAX_LENGTH
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The note to the host on the date + party step (MN-M1): kept as typed, counted as the server counts, sent trimmed. */
class BookingNoteTest {
    private fun loaded() =
        FakeBookingRepository(
            tripBySlug = { AppResult.Success(trip()) },
            departuresFor = { AppResult.Success(saturdays()) },
            placeHold = { AppResult.Success(held()) },
        )

    private fun BookingViewModel.fillGuest() {
        setGuestName("ندى حسن")
        setGuestPhone("010 1234 5678")
    }

    @Test
    fun `the note is sent trimmed with the hold - line breaks kept - and again with the payment`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            vm.setNote("  عندنا طفلين\nواحد عنده ٤ سنين  ")

            vm.placeHold()
            advanceUntilIdle()

            assertEquals("عندنا طفلين\nواحد عنده ٤ سنين", repo.holdRequests.single().note)
            assertEquals("عندنا طفلين\nواحد عنده ٤ سنين", assertNotNull(vm.uiState.value.held).note)
        }

    @Test
    fun `a blank note is left out of the hold`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            vm.setNote(" \n ")

            vm.placeHold()
            advanceUntilIdle()

            assertNull(repo.holdRequests.single().note)
            assertNull(assertNotNull(vm.uiState.value.held).note)
        }

    @Test
    fun `the note is counted in code points after trimming and never cut while typing`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            // An emoji is two UTF-16 units and one character to the server.
            val atLimit = "😀".repeat(NOTE_MAX_LENGTH)
            vm.setNote(" $atLimit ")
            assertEquals(NOTE_MAX_LENGTH, vm.uiState.value.noteLength)
            assertFalse(vm.uiState.value.isNoteTooLong)
            assertTrue(vm.uiState.value.canPlaceHold)

            vm.setNote(atLimit + "a")
            assertEquals(atLimit + "a", vm.uiState.value.note, "kept as typed")
            assertTrue(vm.uiState.value.isNoteTooLong)
            assertFalse(vm.uiState.value.canPlaceHold, "the hold waits until the note fits")
        }

    @Test
    fun `a note too long places no hold`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            vm.setNote("a".repeat(NOTE_MAX_LENGTH + 1))

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            assertNull(vm.uiState.value.held)
        }

    @Test
    fun `a hold handed back instead of placed carries the note to the payment`() =
        runViewModelTest {
            // No hold is placed, so nothing took the note: the checkout sends it (`StartPaymentRequest.note`).
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking()) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored))
            advanceUntilIdle()
            vm.fillGuest()
            vm.setNote("Vegetarian ")

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            assertTrue(vm.uiState.value.heldAlready)
            assertEquals("Vegetarian", assertNotNull(vm.uiState.value.held).note)
        }
}
