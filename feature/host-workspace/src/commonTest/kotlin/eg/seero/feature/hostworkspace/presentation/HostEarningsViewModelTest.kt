package eg.seero.feature.hostworkspace.presentation

import androidx.paging.testing.asSnapshot
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.hostworkspace.data.FakeHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.PAYOUT_PAGE_SIZE
import eg.seero.feature.hostworkspace.data.apiError
import eg.seero.feature.hostworkspace.data.sampleStatement
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** M6-M2: the Earnings tab reads one Cairo month at a time (the server's "this month" first) and pages the payouts. */
@OptIn(ExperimentalCoroutinesApi::class)
class HostEarningsViewModelTest {
    @Test
    fun `this month is asked without a period and the servers month becomes this month`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            assertTrue(vm.uiState.value.loading)
            runCurrent()
            val state = vm.uiState.value
            assertEquals(listOf<String?>(null), repository.statementReads)
            assertEquals("2026-11", state.thisMonth)
            assertEquals("2026-11", state.period)
            assertEquals("2026-11", state.statement?.period)
            assertTrue(state.current)
            assertFalse(state.loading)
            // Nothing after this month; the month before is there.
            assertFalse(state.canGoForward)
            assertTrue(state.canGoBack)
        }

    @Test
    fun `month switching asks for the month before and back - never past this month`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            runCurrent()

            vm.previousMonth()
            runCurrent()
            assertEquals(
                "2026-10",
                vm.uiState.value.statement
                    ?.period,
            )
            assertTrue(vm.uiState.value.canGoForward)

            vm.nextMonth()
            runCurrent()
            assertEquals(
                "2026-11",
                vm.uiState.value.statement
                    ?.period,
            )

            vm.nextMonth()
            runCurrent()
            assertEquals(listOf(null, "2026-10", "2026-11"), repository.statementReads)
        }

    @Test
    fun `january goes back to december of the year before`() {
        assertEquals("2025-12", shiftMonth("2026-01", -1))
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals("2026-09", shiftMonth("2026-10", -1))
        assertEquals("nonsense", shiftMonth("nonsense", -1))
    }

    @Test
    fun `a slow answer for the month left behind never replaces the month asked for`() =
        runViewModelTest {
            val october = CompletableDeferred<AppResult<HostStatementDto>>()
            val repository = FakeHostWorkspaceRepository()
            repository.statement = { period ->
                if (period == "2026-10") october.await() else AppResult.Success(sampleStatement(period = period ?: "2026-11"))
            }
            val vm = HostEarningsViewModel(repository)
            runCurrent()

            vm.previousMonth()
            runCurrent()
            assertTrue(vm.uiState.value.loading)
            assertFalse(vm.uiState.value.current)

            // Back to this month before October came back.
            vm.nextMonth()
            runCurrent()
            assertEquals(
                "2026-11",
                vm.uiState.value.statement
                    ?.period,
            )
            october.complete(AppResult.Success(sampleStatement(period = "2026-10")))
            runCurrent()
            val state = vm.uiState.value
            assertEquals("2026-11", state.period)
            assertEquals("2026-11", state.statement?.period)
            assertTrue(state.current)
            assertFalse(state.loading)
        }

    @Test
    fun `no network on the first read is the failed state - and try again reads this month`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository(statement = { AppResult.Failure(AppError.Network) })
            val vm = HostEarningsViewModel(repository)
            runCurrent()
            assertEquals(AppError.Network, vm.uiState.value.error)
            assertNull(vm.uiState.value.statement)
            assertFalse(vm.uiState.value.loading)

            repository.statement = { AppResult.Success(sampleStatement()) }
            vm.refresh()
            runCurrent()
            assertNull(vm.uiState.value.error)
            assertEquals("2026-11", vm.uiState.value.thisMonth)
            assertEquals(listOf<String?>(null, null), repository.statementReads)
        }

    @Test
    fun `a month that fails keeps the balance on screen and says the month failed`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            runCurrent()
            repository.statement = { AppResult.Failure(AppError.Timeout) }
            vm.previousMonth()
            runCurrent()
            val state = vm.uiState.value
            assertEquals(AppError.Timeout, state.error)
            assertEquals("2026-10", state.period)
            // The last answer stays for the top (balance, terms), but it is not shown as October.
            assertEquals("2026-11", state.statement?.period)
            assertFalse(state.current)
        }

    @Test
    fun `a sign-out drops the last hosts earnings and the next sign-in starts over`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            runCurrent()
            vm.previousMonth()
            runCurrent()
            assertEquals(
                "2026-10",
                vm.uiState.value.statement
                    ?.period,
            )

            repository.signOut()
            runCurrent()
            assertNull(vm.uiState.value.statement)
            assertNull(vm.uiState.value.thisMonth)
            assertFalse(vm.uiState.value.loading)

            repository.signInNow()
            runCurrent()
            assertEquals(listOf(null, "2026-10", null), repository.statementReads)
            assertEquals(
                "2026-11",
                vm.uiState.value.statement
                    ?.period,
            )
        }

    @Test
    fun `each sign-in pages the payouts from page 0 again`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            runCurrent()
            assertEquals(2, vm.payouts.asSnapshot().size)
            repository.signOut()
            runCurrent()
            assertTrue(vm.payouts.asSnapshot().isEmpty())
            repository.signInNow()
            runCurrent()
            assertEquals(2, vm.payouts.asSnapshot().size)
            assertEquals(listOf(0, 0), repository.payoutReads.map { it.first })
        }

    @Test
    fun `an older servers refusal of a suspended host is an error - not a crash`() =
        runViewModelTest {
            val repository =
                FakeHostWorkspaceRepository(statement = { apiError(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.HOST_SUSPENDED) })
            val vm = HostEarningsViewModel(repository)
            runCurrent()
            assertTrue(vm.uiState.value.error is AppError.Api)
        }

    @Test
    fun `payouts page from 0 at the page size - newest first as sent`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = HostEarningsViewModel(repository)
            val shown = vm.payouts.asSnapshot()
            assertEquals(listOf(HostPayoutDto.PAID, HostPayoutDto.VOID), shown.map { it.status })
            assertEquals(0 to PAYOUT_PAGE_SIZE, repository.payoutReads.first())
            // One page in all (totalPages 1): nothing more is asked.
            assertEquals(1, repository.payoutReads.size)
        }
}
