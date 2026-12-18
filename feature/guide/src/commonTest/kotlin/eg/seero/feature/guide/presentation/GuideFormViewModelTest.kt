package eg.seero.feature.guide.presentation

import eg.seero.core.common.phone.MobileProblem
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideRepository
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.api
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.profile
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.GuideLimits
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The guide profile's form (MG-M1, PLAN MG Q1): starts a new profile from the account's name, checks the contract's
 * rules on Save and then live, sends trimmed and normalised, and for an edit only what changed.
 */
class GuideFormViewModelTest {
    @Test
    fun `a new profile starts from the account's name`() =
        runViewModelTest {
            val vm = GuideFormViewModel(FakeGuideRepository(accountName = "Menna Hassan"))

            assertFalse(vm.uiState.value.editing)
            assertEquals("Menna Hassan", vm.uiState.value.name)
        }

    @Test
    fun `a new profile's WhatsApp starts from the account's phone - normalised`() =
        runViewModelTest {
            val repository = FakeGuideRepository().apply { accountPhoneAnswer = { "+20 101 234 5678" } }
            val vm = GuideFormViewModel(repository)
            advanceUntilIdle()

            assertEquals("01012345678", vm.uiState.value.phone)
            assertEquals(null, vm.uiState.value.phoneProblem)
        }

    @Test
    fun `a number typed before the account answers is kept`() =
        runViewModelTest {
            val repository = FakeGuideRepository().apply { accountPhoneAnswer = { "01012345678" } }
            val vm = GuideFormViewModel(repository)
            vm.setPhone("0155")
            advanceUntilIdle()

            assertEquals("0155", vm.uiState.value.phone)
        }

    @Test
    fun `no phone on the account - one that is not an Egyptian mobile - the field stays empty`() =
        runViewModelTest {
            listOf(null, "+971501234567").forEach { phone ->
                val vm = GuideFormViewModel(FakeGuideRepository().apply { accountPhoneAnswer = { phone } })
                advanceUntilIdle()

                assertEquals("", vm.uiState.value.phone, "account phone $phone")
            }
        }

    @Test
    fun `an edit keeps the profile's own WhatsApp - the account's phone is not asked`() =
        runViewModelTest {
            var asked = 0
            val repository =
                FakeGuideRepository(profile()).apply {
                    accountPhoneAnswer = {
                        asked++
                        "01555555555"
                    }
                }
            val vm = GuideFormViewModel(repository)
            advanceUntilIdle()

            assertEquals(profile().phone, vm.uiState.value.phone)
            assertEquals(0, asked)
        }

    @Test
    fun `Save checks every field first - nothing is sent`() =
        runViewModelTest {
            val repository = FakeGuideRepository(accountName = null)
            val vm = GuideFormViewModel(repository)

            vm.setPhone("0101")
            vm.setBio("x".repeat(GuideLimits.MAX_BIO + 1))
            vm.save()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.nameInvalid)
            assertTrue(state.cityInvalid)
            assertTrue(state.languagesInvalid)
            assertIs<MobileProblem.TooShort>(state.phoneProblem)
            assertTrue(state.bioTooLong)
            assertTrue(repository.calls.isEmpty())
        }

    @Test
    fun `create sends trimmed and normalised - in the order the languages were picked - and closes`() =
        runViewModelTest {
            val repository = FakeGuideRepository()
            val vm = GuideFormViewModel(repository)
            vm.setName("  Menna Hassan ")
            vm.setPhone("+20 101 234 5678")
            vm.setCity(" Alexandria ")
            vm.toggleLanguage("fr")
            vm.toggleLanguage("ar")
            vm.setBio("   ")

            vm.save()
            advanceUntilIdle()

            assertEquals(
                listOf(CreateGuideProfileRequest("Menna Hassan", "01012345678", "Alexandria", listOf("fr", "ar"), bio = null)),
                repository.created,
            )
            assertTrue(vm.uiState.value.done)
            assertEquals(listOf(GuideNotice.Created), repository.notices)
        }

    @Test
    fun `a host's or staff sign-in is told it cannot be a guide`() =
        runViewModelTest {
            val repository = FakeGuideRepository().apply { answer = { api(ApiErrorCodes.FORBIDDEN, 403) } }
            val vm = filled(repository)

            vm.save()
            advanceUntilIdle()

            assertEquals(GuideFormProblem.NotAllowed, vm.uiState.value.problem)
            assertFalse(vm.uiState.value.done)
        }

    @Test
    fun `a suspended guide's edit says so - another failure keeps its error`() =
        runViewModelTest {
            val repository =
                FakeGuideRepository(profile()).apply { answer = { api(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.GUIDE_SUSPENDED) } }
            val vm = GuideFormViewModel(repository)
            vm.setCity("Rashid")

            vm.save()
            advanceUntilIdle()
            assertEquals(GuideFormProblem.Suspended, vm.uiState.value.problem)

            repository.answer = { AppResult.Failure(AppError.Timeout) }
            vm.save()
            advanceUntilIdle()
            assertEquals(GuideFormProblem.Failed(AppError.Timeout), vm.uiState.value.problem)
        }

    @Test
    fun `an edit sends only what changed - an emptied bio as empty which removes it`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideFormViewModel(repository)
            assertTrue(vm.uiState.value.editing)
            vm.setCity("Rashid")
            vm.setBio("")

            vm.save()
            advanceUntilIdle()

            assertEquals(listOf(UpdateGuideProfileRequest(city = "Rashid", bio = "")), repository.updated)
            assertEquals(listOf(GuideNotice.Saved), repository.notices)
        }

    @Test
    fun `after a recreated process the profile is read first - an edit is never sent as a create`() =
        runViewModelTest {
            val repository = FakeGuideRepository(null).apply { known = false }
            val stored = profile()
            repository.loadAnswer = { AppResult.Success(stored) }
            val vm = GuideFormViewModel(repository)
            assertTrue(vm.uiState.value.loading)
            vm.save()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.editing)
            assertEquals(stored.city, vm.uiState.value.city)
            vm.setCity("Rashid")
            vm.save()
            advanceUntilIdle()

            assertTrue(repository.created.isEmpty())
            assertEquals(listOf(UpdateGuideProfileRequest(city = "Rashid")), repository.updated)
        }

    @Test
    fun `a failed first read offers a retry and blocks Save`() =
        runViewModelTest {
            val repository = FakeGuideRepository(null).apply { known = false }
            repository.loadAnswer = { AppResult.Failure(AppError.Network) }
            val vm = GuideFormViewModel(repository)
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.uiState.value.loadError)

            vm.save()
            advanceUntilIdle()
            assertTrue(repository.created.isEmpty())

            repository.loadAnswer = { AppResult.Success(null) }
            vm.load()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.loading)
            assertFalse(vm.uiState.value.editing)
            assertEquals(null, vm.uiState.value.loadError)
        }

    @Test
    fun `an edit with nothing changed closes without a request`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideFormViewModel(repository)

            vm.save()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.done)
            assertTrue(repository.calls.isEmpty())
        }

    @Test
    fun `a language is taken out by a second tap`() =
        runViewModelTest {
            val vm = GuideFormViewModel(FakeGuideRepository())
            vm.toggleLanguage("ar")
            vm.toggleLanguage("en")
            vm.toggleLanguage("ar")

            assertEquals(listOf("en"), vm.uiState.value.languages)
        }

    private fun filled(repository: FakeGuideRepository) =
        GuideFormViewModel(repository).apply {
            setPhone("01012345678")
            setCity("Alexandria")
            toggleLanguage("ar")
        }
}
