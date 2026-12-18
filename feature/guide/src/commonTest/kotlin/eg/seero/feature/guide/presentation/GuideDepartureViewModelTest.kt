package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideWorkRepository
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.data.apiError
import eg.seero.feature.guide.data.sampleDeparture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * MG-M2: an accepted date's view (`getGuideDeparture`): loaded, phones hidden outside the server's window, the guide no
 * longer assigned or suspended (nothing of the date stays), a failed re-read keeping what is shown, and a sign-out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideDepartureViewModelTest {
    private fun clockAt(instant: Instant) =
        object : Clock {
            override fun now() = instant
        }

    @Test
    fun `the date loads - phones shown inside the window`() =
        runViewModelTest {
            val vm = GuideDepartureViewModel("d1", FakeGuideWorkRepository(), clockAt(Instant.parse("2026-12-20T02:00:00Z")))
            runCurrent()

            val state = vm.uiState.value
            assertFalse(state.loading)
            assertNotNull(state.departure)
            assertFalse(state.phonesHidden)
        }

    @Test
    fun `before the day before - phones are hidden and the page says when they show`() =
        runViewModelTest {
            val vm = GuideDepartureViewModel("d1", FakeGuideWorkRepository(), clockAt(Instant.parse("2026-12-12T10:00:00Z")))
            runCurrent()
            assertTrue(vm.uiState.value.phonesHidden)
        }

    @Test
    fun `no longer assigned - the date is gone from the screen`() =
        runViewModelTest {
            var assigned = true
            val repository =
                FakeGuideWorkRepository(
                    departure = {
                        if (assigned) {
                            AppResult.Success(sampleDeparture())
                        } else {
                            AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_NOT_ASSIGNED, 403))
                        }
                    },
                )
            val vm = GuideDepartureViewModel("d1", repository)
            runCurrent()
            assigned = false
            vm.load()
            runCurrent()

            assertEquals(GuideRefusal.NotAssigned, vm.uiState.value.refusal)
            assertNull(vm.uiState.value.departure, "the manifest (with phones) is not kept")
        }

    @Test
    fun `suspended`() =
        runViewModelTest {
            val vm =
                GuideDepartureViewModel(
                    "d1",
                    FakeGuideWorkRepository(
                        departure = { AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_SUSPENDED, 403)) },
                    ),
                )
            runCurrent()
            assertEquals(GuideRefusal.Suspended, vm.uiState.value.refusal)
        }

    @Test
    fun `a failed re-read keeps the manifest - a failed first read shows the error`() =
        runViewModelTest {
            var fail = false
            val repository =
                FakeGuideWorkRepository(
                    departure = { if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(sampleDeparture()) },
                )
            val vm = GuideDepartureViewModel("d1", repository)
            runCurrent()
            fail = true
            vm.load()
            runCurrent()
            assertNotNull(vm.uiState.value.departure)
            assertNull(vm.uiState.value.loadError)

            val first = GuideDepartureViewModel("d1", repository)
            runCurrent()
            assertEquals(AppError.Network, first.uiState.value.loadError)
        }

    @Test
    fun `a sign-out forgets the manifest`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = GuideDepartureViewModel("d1", repository)
            runCurrent()

            repository.signedOutState.value = true
            runCurrent()

            assertTrue(vm.uiState.value.signedOut)
            assertNull(vm.uiState.value.departure)
        }
}
