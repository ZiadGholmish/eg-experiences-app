package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.BookingFixtures.held
import eg.seero.feature.booking.data.BookingFixtures.saturdays
import eg.seero.feature.booking.data.BookingFixtures.trip
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.FakeBookingRepository.Companion.SIGNED_IN
import eg.seero.feature.booking.model.AccountContactDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * MP-M5: signed in, "Your details" starts with the account's name and phone (what Profile → Personal info shows);
 * a guest's starts empty, as before. What the person types always wins, however late the account arrives.
 */
class BookingAccountPrefillTest {
    private fun repository(
        signedIn: Boolean = true,
        account: suspend () -> AccountContactDto? = { AccountContactDto(name = "Ziad Gholmish", phone = "01090880757") },
    ) = FakeBookingRepository(
        tripBySlug = { AppResult.Success(trip()) },
        departuresFor = { AppResult.Success(saturdays()) },
        placeHold = { AppResult.Success(held()) },
        accountContact = account,
        signedIn = signedIn,
    )

    @Test
    fun `signed in - the form starts with the account's name and phone - ready to hold`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-2", repository(), FakeActiveHoldStore())
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals("Ziad Gholmish", state.guestName)
            assertEquals("01090880757", state.guestPhone)
            assertTrue(state.canPlaceHold)
        }

    @Test
    fun `the prefilled details are what the hold is placed under`() =
        runViewModelTest {
            val repository = repository()
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()

            vm.placeHold()
            advanceUntilIdle()

            val guest = repository.holdRequests.single().guest
            assertEquals("Ziad Gholmish", guest.name)
            assertEquals("01090880757", guest.phone)
        }

    @Test
    fun `an account phone kept in the international form shows as the national one Profile shows`() =
        runViewModelTest {
            val repository = repository(account = { AccountContactDto(name = "Ziad Gholmish", phone = "+201090880757") })
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals("01090880757", vm.uiState.value.guestPhone)
            assertTrue(vm.uiState.value.isPhoneValid)
        }

    @Test
    fun `a guest's form starts empty and the account is never read`() =
        runViewModelTest {
            val repository = repository(signedIn = false)
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals("", vm.uiState.value.guestName)
            assertEquals("", vm.uiState.value.guestPhone)
            assertEquals(0, repository.accountReads)
        }

    @Test
    fun `an account read that fails leaves the form as a guest's`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-2", repository(account = { null }), FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals("", vm.uiState.value.guestName)
            assertEquals("", vm.uiState.value.guestPhone)
            assertTrue(!vm.uiState.value.isLoading)
        }

    @Test
    fun `an account with a name but no phone yet fills the name only`() =
        runViewModelTest {
            val vm =
                BookingViewModel(SLUG, "dep-2", repository(account = { AccountContactDto(name = "Ziad Gholmish") }), FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals("Ziad Gholmish", vm.uiState.value.guestName)
            assertEquals("", vm.uiState.value.guestPhone)
        }

    @Test
    fun `a late account read never replaces what was typed - the untouched field is still filled`() =
        runViewModelTest {
            val answer = CompletableDeferred<AccountContactDto?>()
            val vm = BookingViewModel(SLUG, "dep-2", repository(account = { answer.await() }), FakeActiveHoldStore())
            advanceUntilIdle()

            vm.setGuestName("Nada Hassan")
            answer.complete(AccountContactDto(name = "Ziad Gholmish", phone = "01090880757"))
            advanceUntilIdle()

            assertEquals("Nada Hassan", vm.uiState.value.guestName)
            assertEquals("01090880757", vm.uiState.value.guestPhone)
        }

    @Test
    fun `a field cleared before the account answers stays empty`() =
        runViewModelTest {
            val answer = CompletableDeferred<AccountContactDto?>()
            val vm = BookingViewModel(SLUG, "dep-2", repository(account = { answer.await() }), FakeActiveHoldStore())
            advanceUntilIdle()

            vm.setGuestPhone("010")
            vm.setGuestPhone("")
            answer.complete(AccountContactDto(name = "Ziad Gholmish", phone = "01090880757"))
            advanceUntilIdle()

            assertEquals("", vm.uiState.value.guestPhone)
            assertEquals("Ziad Gholmish", vm.uiState.value.guestName)
        }

    @Test
    fun `an edited prefilled value is kept - only the form changes and never the account`() =
        runViewModelTest {
            val repository = repository()
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()

            vm.setGuestPhone("01001234567")
            // An account update elsewhere (a fresh session summary) does not bring the account's number back.
            repository.session.value = SIGNED_IN.copy(accountName = "Ziad G.")
            advanceUntilIdle()

            assertEquals("01001234567", vm.uiState.value.guestPhone)
            // One read on opening: the feature has no way to write the account (no `updateMe` in BookingApiService).
            assertEquals(1, repository.accountReads)
        }

    @Test
    fun `signing out while the form is open takes the account's details off - what was typed stays`() =
        runViewModelTest {
            val repository = repository()
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.setGuestName("Nada Hassan")

            repository.session.value = SessionState.SignedOut
            advanceUntilIdle()

            assertEquals("Nada Hassan", vm.uiState.value.guestName)
            assertEquals("", vm.uiState.value.guestPhone)
        }

    @Test
    fun `signing in while the form is open fills the fields not typed in`() =
        runViewModelTest {
            val repository = repository(signedIn = false)
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.setGuestPhone("01001234567")

            repository.session.value = SIGNED_IN
            advanceUntilIdle()

            assertEquals("Ziad Gholmish", vm.uiState.value.guestName)
            assertEquals("01001234567", vm.uiState.value.guestPhone)
        }

    @Test
    fun `an account read still in flight at sign-out never lands`() =
        runViewModelTest {
            val answer = CompletableDeferred<AccountContactDto?>()
            val repository = repository(account = { answer.await() })
            val vm = BookingViewModel(SLUG, "dep-2", repository, FakeActiveHoldStore())
            advanceUntilIdle()

            repository.session.value = SessionState.SignedOut
            advanceUntilIdle()
            answer.complete(AccountContactDto(name = "Ziad Gholmish", phone = "01090880757"))
            advanceUntilIdle()

            assertEquals("", vm.uiState.value.guestName)
            assertEquals("", vm.uiState.value.guestPhone)
        }
}
