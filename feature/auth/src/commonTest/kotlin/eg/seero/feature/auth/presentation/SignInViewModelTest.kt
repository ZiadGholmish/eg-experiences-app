package eg.seero.feature.auth.presentation

import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.auth.data.ContactHint
import eg.seero.feature.auth.data.FakeAuthRepository
import eg.seero.feature.auth.data.FakeAuthRepository.Companion.account
import eg.seero.feature.auth.data.ProfilePrompt
import eg.seero.feature.auth.data.ProviderResult
import eg.seero.feature.auth.data.profilePrompt
import eg.seero.feature.auth.model.AccountDto
import eg.seero.feature.auth.model.AuthProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The sign-in sheet (M3-M0): the provider gets the nonce's hash and our backend the raw nonce; a first
 * sign-in asks for name and phone (M3-M0b: in the app-wide sheet); a cancelled provider sheet is no
 * error; errors branch on the code.
 */
class SignInViewModelTest {
    private fun vm(
        repository: FakeAuthRepository,
        hint: ContactHint? = null,
    ) = SignInViewModel(repository, hint = hint, nonces = { RAW }, hash = { "sha($it)" })

    private fun SignInViewModel.provide(result: ProviderResult) = onProviderResult(uiState.value.request!!, result)

    @Test
    fun `a tap asks the screen to run the provider with the hashed nonce`() =
        runViewModelTest {
            val vm = vm(FakeAuthRepository())

            vm.start(AuthProvider.Google)

            val request = vm.uiState.value.request!!
            assertEquals(AuthProvider.Google, request.provider)
            assertEquals("sha($RAW)", request.hashedNonce)
            assertEquals(AuthProvider.Google, vm.uiState.value.busy)
        }

    @Test
    fun `the provider token goes to the backend with the raw nonce and Apple's name`() =
        runViewModelTest {
            val repository = FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Success(account(profileComplete = true)) })
            val vm = vm(repository)

            vm.start(AuthProvider.Apple)
            vm.provide(ProviderResult.Success(idToken = "apple.jwt", fullName = "Sara Ali"))
            advanceUntilIdle()

            assertEquals(FakeAuthRepository.SignInCall(AuthProvider.Apple, "apple.jwt", RAW, "Sara Ali"), repository.signIns.single())
            assertEquals(SignInUiState.Step.Done, vm.uiState.value.step)
        }

    /** M3-M0b: the name and phone are asked in the app-wide sheet, so the sign-in itself is done. */
    @Test
    fun `a first sign-in finishes and asks in the sheet for only what the account lacks`() =
        runViewModelTest {
            val repository = FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Success(account(name = "Sara")) })
            val vm = vm(repository)

            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()

            assertEquals(SignInUiState.Step.Done, vm.uiState.value.step)
            // GAP-M1: the account has the name, so only the phone is asked.
            assertEquals(
                ProfilePrompt(name = "Sara", phone = "", provider = "google", askName = false, askPhone = true),
                repository.prompt.value,
            )
        }

    /** GAP-M1 (user 2026-12-18): checkout's sign-in carries the booking's contact; the sheet starts with it. */
    @Test
    fun `a sign-in from checkout prefills the missing fields with the booking's contact - the account's own win`() =
        runViewModelTest {
            val repository = FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Success(account(name = "Sara Google")) })
            val vm = vm(repository, hint = ContactHint.of(name = "Sara Ali", phone = "+20 101 234 5678"))

            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()

            assertEquals(ContactHint("Sara Ali", "01012345678"), repository.signIns.single().hint)
            assertEquals(
                ProfilePrompt(name = "Sara Google", phone = "01012345678", provider = "google", askName = false, askPhone = true),
                repository.prompt.value,
            )
        }

    @Test
    fun `an account with neither is asked for both - prefilled from the booking and not said to be from Google`() =
        runViewModelTest {
            val repository = FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Success(account()) })
            val vm = vm(repository, hint = ContactHint.of(name = " Sara Ali ", phone = "01012345678"))

            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()

            assertEquals(
                ProfilePrompt(
                    name = "Sara Ali",
                    phone = "01012345678",
                    provider = "google",
                    askName = true,
                    askPhone = true,
                    nameFromAccount = false,
                ),
                repository.prompt.value,
            )
        }

    @Test
    fun `a booking phone that is not an Egyptian mobile is not offered`() =
        runViewModelTest {
            assertEquals(ContactHint("Sara", null), ContactHint.of("Sara", "+44 20 7946 0958"))
            assertNull(ContactHint.of(" ", ""))
        }

    @Test
    fun `a sign-in with a complete profile asks for nothing`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(signIn = {
                    _,
                    _,
                    _,
                    _,
                    ->
                    AppResult.Success(account(name = "Sara", phone = "01012345678", profileComplete = true))
                })
            val vm = vm(repository)

            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()

            assertNull(repository.prompt.value)
        }

    @Test
    fun `a cancelled provider sheet is no error and frees the buttons`() =
        runViewModelTest {
            val repository = FakeAuthRepository()
            val vm = vm(repository)
            vm.start(AuthProvider.Google)

            vm.provide(ProviderResult.Cancelled)

            assertNull(vm.uiState.value.busy)
            assertFalse(vm.uiState.value.failed)
            assertNull(vm.uiState.value.error)
            assertTrue(repository.signIns.isEmpty())
        }

    @Test
    fun `a refused token keeps the sheet open with the error code`() =
        runViewModelTest {
            val refused = AppError.Api(ApiErrorCodes.UNAUTHORIZED, "no", 401)
            val vm = vm(FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Failure(refused) }))
            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()

            assertEquals(refused, vm.uiState.value.error)
            assertEquals(SignInUiState.Step.Choose, vm.uiState.value.step)
            assertNull(vm.uiState.value.busy)
        }

    @Test
    fun `a stale provider answer is ignored and a second tap while busy does nothing`() =
        runViewModelTest {
            val repository = FakeAuthRepository()
            val vm = vm(repository)
            vm.start(AuthProvider.Google)
            val first = vm.uiState.value.request!!

            vm.start(AuthProvider.Apple)
            assertEquals(first, vm.uiState.value.request, "busy: the second tap is ignored")

            vm.onProviderResult(first.copy(rawNonce = "other"), ProviderResult.Success("x"))
            advanceUntilIdle()
            assertTrue(repository.signIns.isEmpty())
        }

    @Test
    fun `opened while signed in with an incomplete profile finishes and asks for the details`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(initial = SessionState.SignedIn("Sara", profileComplete = false, providers = setOf("google")))
            val vm = vm(repository)
            advanceUntilIdle()

            assertEquals(SignInUiState.Step.Done, vm.uiState.value.step)
            assertEquals("Sara", repository.prompt.value?.name)
            // The session has the name, so the phone is what is missing.
            assertEquals(false, repository.prompt.value?.askName)
            assertEquals(true, repository.prompt.value?.askPhone)
        }

    /**
     * GAP-M1 review #2: opened signed in, the account has no name but a phone. What is missing is read from the account, so
     * only the name is asked; the account's phone is neither shown for editing nor replaced by the booking's.
     */
    @Test
    fun `opened signed in without a name - the account's phone wins and only the name is asked`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(
                    initial = SessionState.SignedIn(accountName = null, profileComplete = false, providers = setOf("google")),
                    currentAccount = { AppResult.Success(account(phone = "01099998888")) },
                )
            vm(repository, hint = ContactHint.of(name = "Sara Ali", phone = "01012345678"))
            advanceUntilIdle()

            assertEquals(
                ProfilePrompt(
                    name = "Sara Ali",
                    phone = "01099998888",
                    provider = "google",
                    askName = true,
                    askPhone = false,
                    nameFromAccount = false,
                ),
                repository.prompt.value,
            )

            // Saved as shown: the phone is not asked, so it is not sent.
            val sheet = CompleteProfileViewModel(repository)
            advanceUntilIdle()
            sheet.save()
            advanceUntilIdle()
            assertEquals("Sara Ali" to null, repository.profiles.single())
        }

    @Test
    fun `opened signed in without a name and no account read - the booking's phone is not offered over an unknown one`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(
                    initial = SessionState.SignedIn(accountName = null, profileComplete = false, providers = setOf("google")),
                )
            vm(repository, hint = ContactHint.of(name = "Sara Ali", phone = "01012345678"))
            advanceUntilIdle()

            assertEquals("", repository.prompt.value?.phone)
            assertEquals("Sara Ali", repository.prompt.value?.name)
        }

    /**
     * GAP-M1 R2-1: the screen is popped on its first frame, which clears its view model; the ask must not go with it.
     * `getMe` answers only after the view model's scope is gone.
     */
    @Test
    fun `the ask survives the screen being closed before the account read answers`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<AccountDto>>()
            val repository =
                FakeAuthRepository(
                    initial = SessionState.SignedIn(accountName = null, profileComplete = false, providers = setOf("google")),
                    currentAccount = { answer.await() },
                )
            val vm = vm(repository, hint = ContactHint.of(name = "Sara Ali", phone = "01012345678"))
            advanceUntilIdle()
            assertNull(repository.prompt.value, "nothing asked before the account answers")

            vm.viewModelScope.cancel() // what clearing the popped entry's view model does
            answer.complete(AppResult.Success(account(phone = "01099998888")))
            advanceUntilIdle()

            assertEquals(true, repository.prompt.value?.askName)
            assertEquals(false, repository.prompt.value?.askPhone)
        }

    /** GAP-M1 R2-2: a refused read signs an account that is gone out; no ask shows over the signed-out app. */
    @Test
    fun `a refused account read that signs out asks nothing`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(
                    initial = SessionState.SignedIn(accountName = "Sara", profileComplete = false, providers = setOf("google")),
                )
            repository.currentAccount = {
                repository.state.value = SessionState.SignedOut // SeeroAuth drops the tokens before the call returns
                AppResult.Failure(AppError.Api(ApiErrorCodes.UNAUTHORIZED, message = null, httpStatus = 401))
            }
            vm(repository)
            advanceUntilIdle()

            assertNull(repository.prompt.value)
        }

    @Test
    fun `a refused account read asks nothing even while the session still looks signed in`() =
        runViewModelTest {
            val repository =
                FakeAuthRepository(
                    initial = SessionState.SignedIn(accountName = "Sara", profileComplete = false, providers = setOf("google")),
                    currentAccount = { AppResult.Failure(AppError.Api(ApiErrorCodes.UNAUTHORIZED, message = null, httpStatus = 401)) },
                )
            vm(repository)
            advanceUntilIdle()

            assertNull(repository.prompt.value)
        }

    @Test
    fun `a sign-out or a completed profile during the read asks nothing`() =
        runViewModelTest {
            val incomplete = SessionState.SignedIn(accountName = "Sara", profileComplete = false, providers = setOf("google"))
            for (after in listOf(SessionState.SignedOut, incomplete.copy(profileComplete = true))) {
                val repository = FakeAuthRepository(initial = incomplete)
                repository.currentAccount = {
                    repository.state.value = after
                    AppResult.Failure(AppError.Network)
                }
                vm(repository)
                advanceUntilIdle()

                assertNull(repository.prompt.value, "after $after")
            }
        }

    /** GAP-M1 review #3: the server says incomplete but both are set; both are shown rather than an empty sheet. */
    @Test
    fun `an account said incomplete with both set is asked for both - with its own values`() {
        val prompt = account(name = "Sara", phone = "01099998888").profilePrompt(ContactHint.of("Other", "01012345678"))

        assertEquals(
            ProfilePrompt(name = "Sara", phone = "01099998888", provider = "google", askName = true, askPhone = true),
            prompt,
        )
    }

    /** M3-M0b: the inline buttons live as long as their tab; after a sign-out they work again. */
    @Test
    fun `after a sign-out the same buttons sign in again`() =
        runViewModelTest {
            val repository = FakeAuthRepository(signIn = { _, _, _, _ -> AppResult.Success(account(profileComplete = true)) })
            val vm = vm(repository)
            vm.start(AuthProvider.Google)
            vm.provide(ProviderResult.Success("google.jwt"))
            advanceUntilIdle()
            assertEquals(SignInUiState.Step.Done, vm.uiState.value.step)

            repository.state.value = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))
            advanceUntilIdle()
            repository.state.value = SessionState.SignedOut
            advanceUntilIdle()
            vm.start(AuthProvider.Google)

            assertEquals(SignInUiState.Step.Choose, vm.uiState.value.step)
            assertEquals(
                AuthProvider.Google,
                vm.uiState.value.request
                    ?.provider,
            )
        }

    private companion object {
        const val RAW = "0123456789abcdef0123456789abcdef"
    }
}
