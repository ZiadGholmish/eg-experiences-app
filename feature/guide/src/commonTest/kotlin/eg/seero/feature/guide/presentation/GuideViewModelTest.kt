package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideRepository
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.api
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.profile
import eg.seero.feature.guide.data.GuideNotice
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The guide page (MG-M1): no profile offers to create one, a profile shows, a suspended guide (FORBIDDEN with reason
 * `GUIDE_SUSPENDED`) sees only that, the photo's and the code's actions, and the notices of the pages above it.
 */
class GuideViewModelTest {
    @Test
    fun `no profile yet - loaded with nothing to show but the way to create one`() =
        runViewModelTest {
            val vm = GuideViewModel(FakeGuideRepository())
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.loading)
            assertNull(state.loadError)
            assertFalse(state.hasProfile)
        }

    @Test
    fun `a profile is shown`() =
        runViewModelTest {
            val vm = GuideViewModel(FakeGuideRepository().apply { loadAnswer = { AppResult.Success(profile()) } })
            advanceUntilIdle()

            assertEquals(
                "K7Q2MX",
                vm.uiState.value.profile
                    ?.inviteCode,
            )
        }

    @Test
    fun `a suspended guide sees the suspended page - by the reason not the message`() =
        runViewModelTest {
            val repository =
                FakeGuideRepository().apply {
                    loadAnswer =
                        { api(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.GUIDE_SUSPENDED) }
                }
            val vm = GuideViewModel(repository)
            advanceUntilIdle()

            assertTrue(vm.uiState.value.suspended)
            assertNull(vm.uiState.value.loadError)
        }

    @Test
    fun `a FORBIDDEN without the reason is an ordinary failure`() =
        runViewModelTest {
            val vm = GuideViewModel(FakeGuideRepository().apply { loadAnswer = { api(ApiErrorCodes.FORBIDDEN, 403) } })
            advanceUntilIdle()

            assertFalse(vm.uiState.value.suspended)
            assertIs<AppError.Api>(vm.uiState.value.loadError)
        }

    @Test
    fun `a failed re-read keeps the profile on screen`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideViewModel(repository)
            advanceUntilIdle()
            repository.loadAnswer = { AppResult.Failure(AppError.Network) }

            vm.load()
            advanceUntilIdle()

            assertNull(vm.uiState.value.loadError)
            assertEquals(
                "K7Q2MX",
                vm.uiState.value.profile
                    ?.inviteCode,
            )
        }

    @Test
    fun `a new code replaces the old one and is said`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            repository.answer = { AppResult.Success(profile(code = "P3W8ZD")) }
            val vm = GuideViewModel(repository)
            advanceUntilIdle()

            vm.rotateInviteCode()
            advanceUntilIdle()

            assertEquals(listOf("rotate"), repository.calls)
            assertEquals(
                "P3W8ZD",
                vm.uiState.value.profile
                    ?.inviteCode,
            )
            assertEquals(GuideMessage.Rotated, vm.uiState.value.message)
            assertFalse(vm.uiState.value.rotating)
        }

    @Test
    fun `too many new codes says so - the code stays`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile()).apply { answer = { api(ApiErrorCodes.RATE_LIMITED, 429) } }
            val vm = GuideViewModel(repository)
            advanceUntilIdle()

            vm.rotateInviteCode()
            advanceUntilIdle()

            assertEquals(
                "K7Q2MX",
                vm.uiState.value.profile
                    ?.inviteCode,
            )
            val message = assertIs<GuideMessage.Failed>(vm.uiState.value.message)
            assertEquals(ApiErrorCodes.RATE_LIMITED, (message.error as AppError.Api).code)
        }

    @Test
    fun `a photo is uploaded - its failures get the photo's own words`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideViewModel(repository)
            advanceUntilIdle()

            vm.photoPicked(listOf(byteArrayOf(1, 2)), failed = 0)
            advanceUntilIdle()
            assertEquals(listOf("photo"), repository.calls)
            assertFalse(vm.uiState.value.photoBusy)

            repository.answer = { api(ApiErrorCodes.VALIDATION_FAILED, 413) }
            vm.photoPicked(listOf(byteArrayOf(1)), failed = 0)
            advanceUntilIdle()
            assertEquals(GuideMessage.PhotoTooBig, vm.uiState.value.message)

            // A proxy's 413 (dev nginx, 2026-12-19) is an HTML page, not the envelope: the same words, and not busy after.
            repository.answer = { api(ApiErrorCodes.NON_JSON_RESPONSE, 413) }
            vm.photoPicked(listOf(byteArrayOf(1)), failed = 0)
            advanceUntilIdle()
            assertEquals(GuideMessage.PhotoTooBig, vm.uiState.value.message)
            assertFalse(vm.uiState.value.photoBusy)

            repository.answer = { api(ApiErrorCodes.UNSUPPORTED_MEDIA_TYPE, 415) }
            vm.photoPicked(listOf(byteArrayOf(1)), failed = 0)
            advanceUntilIdle()
            assertEquals(GuideMessage.PhotoUnreadable, vm.uiState.value.message)

            vm.photoPicked(emptyList(), failed = 1)
            assertEquals(GuideMessage.PhotoUnreadable, vm.uiState.value.message)
            assertEquals(4, repository.calls.size, "an unreadable pick sends nothing")
        }

    @Test
    fun `suspended while on the page - an action turns it into the suspended page`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideViewModel(repository)
            advanceUntilIdle()
            repository.answer = { api(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.GUIDE_SUSPENDED) }

            vm.removePhoto()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.suspended)
        }

    @Test
    fun `a save on a page above is said once back`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile())
            val vm = GuideViewModel(repository)
            advanceUntilIdle()

            repository.setNotice(GuideNotice.Created)
            advanceUntilIdle()

            assertEquals(GuideMessage.Created, vm.uiState.value.message)
            assertNull(repository.notice.value, "taken, so it is said once")
            vm.messageShown()
            assertNull(vm.uiState.value.message)
        }
}
