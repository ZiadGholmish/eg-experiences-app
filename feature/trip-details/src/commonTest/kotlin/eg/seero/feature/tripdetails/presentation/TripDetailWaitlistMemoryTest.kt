package eg.seero.feature.tripdetails.presentation

import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.BrokenWaitlistJoinsStore
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.FixedClock
import eg.seero.core.testing.TEST_NOW
import eg.seero.core.testing.runViewModelTest
import eg.seero.core.testing.storedJoin
import eg.seero.feature.tripdetails.data.FakeTripDetailRepository
import eg.seero.feature.tripdetails.data.TripFixtures.detail
import eg.seero.feature.tripdetails.data.TripFixtures.saturdays
import eg.seero.feature.tripdetails.model.DepartureDto
import eg.seero.feature.tripdetails.model.TripDetailDto
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

/**
 * The trip page remembers waiting-list joins on the device (M4-M5). "Restart" is a new view model
 * over the same store. `dep-3` (Sat 24 Oct) is the fixtures' sold-out date, `dep-2` a bookable one;
 * the clock stands on Sat 10 Oct.
 */
class TripDetailWaitlistMemoryTest {
    private val slug = "burullus-dawn"

    private fun repo(
        dates: List<DepartureDto> = saturdays(),
        live: AppResult<List<DepartureDto>> = AppResult.Success(dates),
        trip: AppResult<TripDetailDto> = AppResult.Success(detail(dates = dates)),
    ) = FakeTripDetailRepository(
        tripBySlug = { trip },
        departuresFor = { live },
        joinWaitlist = { _, _ -> AppResult.Success(Unit) },
    )

    private fun TestScope.open(
        store: FakeWaitlistJoinsStore,
        repository: FakeTripDetailRepository = repo(),
        clock: FixedClock = FixedClock(),
    ): TripDetailViewModel = TripDetailViewModel(slug, repository, WaitlistMemory(store, clock)).also { advanceUntilIdle() }

    private fun soldOut(id: String) = saturdays().map { if (it.id == id) it.asSoldOut() else it }

    private fun DepartureDto.asSoldOut() = copy(seatsRemaining = 0, soldOut = true, bookable = false, unavailableReason = "SOLD_OUT")

    private fun DepartureDto.asBookable() = copy(seatsRemaining = 3, soldOut = false, bookable = true, unavailableReason = null)

    @Test
    fun `a join is remembered trimmed - after a restart the date reads joined with its email and the form is not offered`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore()
            val first = open(store)
            first.selectDeparture("dep-3")
            first.openWaitlist()
            first.setWaitlistEmail("  Sara@Example.com ")
            first.increaseWaitlistParty()
            first.joinWaitlist()
            advanceUntilIdle()

            val saved = store.joins.value.single()
            assertEquals("dep-3", saved.departureId)
            assertEquals(slug, saved.tripSlug)
            assertEquals("2026-10-24", saved.date)
            assertEquals(2, saved.partySize)
            assertEquals("Sara@Example.com", saved.email)
            assertEquals(TEST_NOW.toString(), saved.joinedAt)

            val restarted = open(store)
            assertEquals(mapOf("dep-3" to "Sara@Example.com"), restarted.uiState.value.joinedWaitlists)
            restarted.selectDeparture("dep-3")
            assertEquals("Sara@Example.com", restarted.uiState.value.joinedEmail)
            restarted.openWaitlist()
            assertNull(restarted.uiState.value.openWaitlist, "already on the list: no form")
            assertNull(restarted.uiState.value.waitlistOutcome)
        }

    @Test
    fun `a stored date that is bookable again is dropped and says seats opened up once`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(listOf(storedJoin(departureId = "dep-2", date = "2026-10-17")))

            val vm = open(store)

            assertEquals(WaitlistOutcome("dep-2", saturdays()[1].date, WaitlistOutcome.Kind.SeatsOpened), vm.uiState.value.waitlistOutcome)
            assertTrue(
                vm.uiState.value.joinedWaitlists
                    .isEmpty(),
            )
            assertTrue(store.joins.value.isEmpty())

            val again = open(store)
            assertNull(again.uiState.value.waitlistOutcome, "said once: the join is gone")
        }

    @Test
    fun `a stored date still sold out is kept`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(listOf(storedJoin()))

            val vm = open(store)

            assertEquals(listOf(storedJoin()), store.joins.value)
            assertEquals(setOf("dep-3"), vm.uiState.value.joinedWaitlists.keys)
            assertNull(vm.uiState.value.waitlistOutcome)
        }

    @Test
    fun `a date that has passed is dropped - on any trip`() =
        runViewModelTest {
            val store =
                FakeWaitlistJoinsStore(
                    listOf(storedJoin(), storedJoin(departureId = "other-old", tripSlug = "white-desert", date = "2026-10-09")),
                )
            val clock = FixedClock()

            open(store, clock = clock)
            assertEquals(listOf("dep-3"), store.joins.value.map { it.departureId }, "yesterday's join on another trip is gone")

            // Two weeks on, the sold-out Saturday has run. The server would no longer list it either way.
            clock.now = TEST_NOW + 15.days
            val later = open(store, repo(dates = saturdays().filter { it.id != "dep-3" }), clock)
            assertTrue(store.joins.value.isEmpty())
            assertTrue(
                later.uiState.value.joinedWaitlists
                    .isEmpty(),
            )
        }

    @Test
    fun `a stored date now cancelled or closed or no longer listed is dropped silently`() =
        runViewModelTest {
            val store =
                FakeWaitlistJoinsStore(
                    listOf(
                        storedJoin(departureId = "dep-3"),
                        storedJoin(departureId = "dep-4", date = "2026-10-31"),
                        storedJoin(departureId = "dep-gone", date = "2026-11-07"),
                    ),
                )
            val dates =
                saturdays().map {
                    when (it.id) {
                        "dep-3" -> it.copy(unavailableReason = "CANCELLED")
                        "dep-4" -> it.copy(bookable = false, unavailableReason = "CLOSED")
                        else -> it
                    }
                }

            val vm = open(store, repo(dates = dates))

            assertTrue(store.joins.value.isEmpty())
            assertNull(vm.uiState.value.waitlistOutcome)
        }

    @Test
    fun `another trip's join is not judged against this trip's dates`() =
        runViewModelTest {
            val elsewhere = storedJoin(departureId = "dep-77", tripSlug = "white-desert", date = "2026-10-24")
            val store = FakeWaitlistJoinsStore(listOf(elsewhere))

            val vm = open(store)

            assertEquals(listOf(elsewhere), store.joins.value)
            assertTrue(
                vm.uiState.value.joinedWaitlists
                    .isEmpty(),
                "and it does not read as joined here",
            )
        }

    @Test
    fun `when no read answers nothing is dropped`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(listOf(storedJoin(departureId = "dep-2", date = "2026-10-17")))

            val vm = open(store, repo(live = AppResult.Failure(AppError.Network), trip = AppResult.Failure(AppError.Network)))

            assertEquals(1, store.joins.value.size)
            assertNull(vm.uiState.value.waitlistOutcome)
        }

    @Test
    fun `when the live dates fail the trip's own dates decide`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(listOf(storedJoin(departureId = "dep-2", date = "2026-10-17"), storedJoin()))

            val vm = open(store, repo(live = AppResult.Failure(AppError.Network)))

            assertEquals(listOf("dep-3"), store.joins.value.map { it.departureId })
            assertEquals(
                WaitlistOutcome.Kind.SeatsOpened,
                vm.uiState.value.waitlistOutcome
                    ?.kind,
            )
        }

    @Test
    fun `two joins on two dates are both remembered by date`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(listOf(storedJoin(departureId = "dep-4", date = "2026-10-31", email = "omar@example.com")))
            val vm = open(store, repo(dates = soldOut("dep-4")))
            vm.selectDeparture("dep-3")
            vm.openWaitlist()
            vm.setWaitlistEmail("sara@example.com")
            vm.joinWaitlist()
            advanceUntilIdle()

            val restarted = open(store, repo(dates = soldOut("dep-4")))

            assertEquals(mapOf("dep-4" to "omar@example.com", "dep-3" to "sara@example.com"), restarted.uiState.value.joinedWaitlists)
        }

    @Test
    fun `a store that cannot be written - the join still shows in this visit and no error reaches the page`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore(failWrites = true)
            val vm = open(store)
            vm.selectDeparture("dep-3")
            vm.openWaitlist()
            vm.setWaitlistEmail("sara@example.com")

            vm.joinWaitlist()
            advanceUntilIdle()

            assertEquals("sara@example.com", vm.uiState.value.joinedEmail)
            assertNull(vm.uiState.value.error)
            assertNull(vm.uiState.value.waitlist)
            assertTrue(store.joins.value.isEmpty(), "nothing was written, and nothing crashed")
        }

    @Test
    fun `a store that cannot be read - the page loads and joining works as before`() =
        runViewModelTest {
            val repository = repo()
            val vm = TripDetailViewModel(slug, repository, WaitlistMemory(BrokenWaitlistJoinsStore(), FixedClock()))
            advanceUntilIdle()

            assertEquals(saturdays(), vm.uiState.value.departures)
            assertTrue(
                vm.uiState.value.joinedWaitlists
                    .isEmpty(),
            )
            assertNull(vm.uiState.value.error)

            vm.selectDeparture("dep-3")
            vm.openWaitlist()
            vm.setWaitlistEmail("sara@example.com")
            vm.joinWaitlist()
            advanceUntilIdle()
            assertEquals("sara@example.com", vm.uiState.value.joinedEmail)
        }

    @Test
    fun `a refused join whose re-read shows seats also forgets a join stored meanwhile`() =
        runViewModelTest {
            val store = FakeWaitlistJoinsStore()
            val repository = repo()
            val vm = open(store, repository)
            vm.selectDeparture("dep-3")
            vm.openWaitlist()
            vm.setWaitlistEmail("sara@example.com")
            // Another writer (an earlier visit's late save) stores the date after the form opened.
            store.save(storedJoin())
            advanceUntilIdle()
            repository.joinWaitlist =
                { _, _ -> AppResult.Failure(AppError.Api(code = ApiErrorCodes.CONFLICT, message = "not read", httpStatus = 409)) }
            repository.departuresFor =
                {
                    AppResult.Success(
                        saturdays().map { if (it.id == "dep-3") it.asBookable() else it },
                    )
                }

            vm.joinWaitlist()
            advanceUntilIdle()

            assertEquals(
                WaitlistOutcome.Kind.SeatsOpened,
                vm.uiState.value.waitlistOutcome
                    ?.kind,
            )
            assertTrue(store.joins.value.isEmpty())
        }
}
