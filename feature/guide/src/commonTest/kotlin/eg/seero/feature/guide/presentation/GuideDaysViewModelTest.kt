package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideRepository
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.profile
import eg.seero.feature.guide.data.GuideNotice
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The days calendar (MG-M1, PLAN MG Q5): Cairo's today to a year ahead, a tap marks or clears a day, Save sends the
 * whole list in order, and nothing is sent when nothing changed.
 */
class GuideDaysViewModelTest {
    /** 22:30 UTC on 8 December is already 9 December in Cairo (UTC+2). */
    private val clock =
        object : Clock {
            override fun now() = Instant.parse("2026-12-08T22:30:00Z")
        }

    private val today = LocalDate(2026, 12, 9)

    @Test
    fun `today is Cairo's - the range runs a year ahead - past days are dropped`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile(days = listOf(LocalDate(2026, 12, 1), LocalDate(2026, 12, 20))))
            val vm = GuideDaysViewModel(repository, clock)

            val state = vm.uiState.value
            assertEquals(today, state.today)
            assertEquals(LocalDate(2027, 12, 9), state.lastDay)
            assertEquals(LocalDate(2026, 12, 1), state.month)
            assertEquals(setOf(LocalDate(2026, 12, 20)), state.selected)
            assertFalse(state.canGoBack)
        }

    @Test
    fun `days are marked and cleared - outside the range nothing happens - Save sends the whole list in order`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile(days = listOf(LocalDate(2026, 12, 20))))
            val vm = GuideDaysViewModel(repository, clock)

            vm.toggle(LocalDate(2027, 1, 5))
            vm.toggle(LocalDate(2026, 12, 10))
            vm.toggle(LocalDate(2026, 12, 20))
            vm.toggle(LocalDate(2026, 12, 8))
            vm.toggle(LocalDate(2027, 12, 10))
            vm.save()
            advanceUntilIdle()

            assertEquals(listOf(listOf(LocalDate(2026, 12, 10), LocalDate(2027, 1, 5))), repository.daysSent)
            assertTrue(vm.uiState.value.done)
            assertEquals(listOf(GuideNotice.DaysSaved), repository.notices)
        }

    @Test
    fun `left open past Cairo's midnight - Save drops the day that has just passed`() =
        runViewModelTest {
            var now = Instant.parse("2026-12-08T22:30:00Z")
            val movingClock =
                object : Clock {
                    override fun now() = now
                }
            val repository = FakeGuideRepository(profile(days = listOf(LocalDate(2026, 12, 20))))
            val vm = GuideDaysViewModel(repository, movingClock)
            vm.toggle(today)

            now = Instant.parse("2026-12-09T22:30:00Z")
            vm.save()
            advanceUntilIdle()

            assertEquals(listOf(listOf(LocalDate(2026, 12, 20))), repository.daysSent)
        }

    @Test
    fun `nothing changed - Save closes without a request`() =
        runViewModelTest {
            val repository = FakeGuideRepository(profile(days = listOf(LocalDate(2026, 12, 20))))
            val vm = GuideDaysViewModel(repository, clock)
            vm.toggle(LocalDate(2026, 12, 21))
            vm.toggle(LocalDate(2026, 12, 21))

            vm.save()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.done)
            assertTrue(repository.calls.isEmpty())
        }

    @Test
    fun `the months stop at the range's ends`() =
        runViewModelTest {
            val vm = GuideDaysViewModel(FakeGuideRepository(profile()), clock)

            vm.previousMonth()
            assertEquals(LocalDate(2026, 12, 1), vm.uiState.value.month)
            repeat(20) { vm.nextMonth() }
            assertEquals(LocalDate(2027, 12, 1), vm.uiState.value.month)
            assertFalse(vm.uiState.value.canGoForward)
        }

    @Test
    fun `without the profile in memory it is read first - a failed save keeps the marks`() =
        runViewModelTest {
            val repository =
                FakeGuideRepository().apply {
                    loadAnswer =
                        { AppResult.Success(profile(days = listOf(LocalDate(2026, 12, 20)))) }
                }
            val vm = GuideDaysViewModel(repository, clock)
            advanceUntilIdle()
            assertEquals(1, repository.loads)
            assertEquals(setOf(LocalDate(2026, 12, 20)), vm.uiState.value.selected)

            repository.answer = { AppResult.Failure(AppError.Network) }
            vm.clear()
            vm.save()
            advanceUntilIdle()

            assertEquals(GuideFormProblem.Failed(AppError.Network), vm.uiState.value.problem)
            assertTrue(
                vm.uiState.value.selected
                    .isEmpty(),
            )
            assertFalse(vm.uiState.value.done)
        }
}
