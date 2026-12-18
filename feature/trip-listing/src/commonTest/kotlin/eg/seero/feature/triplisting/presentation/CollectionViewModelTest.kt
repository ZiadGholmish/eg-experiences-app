package eg.seero.feature.triplisting.presentation

import androidx.paging.testing.ErrorRecovery
import androidx.paging.testing.LoadErrorHandler
import androidx.paging.testing.SnapshotLoader
import androidx.paging.testing.asSnapshot
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.triplisting.data.FakeTripListingRepository
import eg.seero.feature.triplisting.data.TripFixtures.collectionPage
import eg.seero.feature.triplisting.data.TripFixtures.trip
import eg.seero.feature.triplisting.data.waitlistMemory
import eg.seero.feature.triplisting.model.CollectionDto
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A campaign's page (MC-M1): its paged trips, the header from the first page, and "ended" on the server's NOT_FOUND. */
class CollectionViewModelTest {
    @Test
    fun `the campaign's trips page by page - the header from the first page`() =
        runViewModelTest {
            val repository =
                FakeTripListingRepository(collection = {
                    _,
                    p,
                    ->
                    collectionPage(listOf(trip(p)), page = p, totalPages = 2, totalItems = 2)
                })
            val vm = CollectionViewModel(SLUG, "Featured", repository, waitlistMemory())
            assertEquals("Featured", vm.uiState.value.title, "the opener's title until the page names it")
            assertNull(vm.uiState.value.shareUrl, "no Share before the server gives the link")

            val shown = vm.snapshot { appendScrollWhile { true } }

            assertEquals(listOf("trip-0", "trip-1"), shown.map { it.slug })
            assertEquals(listOf(SLUG to 0, SLUG to 1), repository.collectionRequests)
            val state = vm.uiState.value
            assertEquals("Bus, guide and lunch, all in", state.title)
            assertEquals("Every trip here includes the bus from Cairo, a guide and lunch.", state.text)
            assertEquals("https://seero.eg/c/all-in-trips", state.shareUrl)
            assertEquals(2L, state.totalItems)
            assertFalse(state.ended)
        }

    @Test
    fun `NOT_FOUND is a campaign that has ended`() =
        runViewModelTest {
            val vm = CollectionViewModel(SLUG, null, FakeTripListingRepository(collection = { _, _ -> NOT_FOUND }), waitlistMemory())

            vm.snapshot()

            assertTrue(vm.uiState.value.ended)
        }

    @Test
    fun `a next page that is NOT_FOUND ends it too - rather than a retry that can never work`() =
        runViewModelTest {
            val repository =
                FakeTripListingRepository(
                    collection = { _, p -> if (p == 0) collectionPage(listOf(trip(0)), totalPages = 2, totalItems = 2) else NOT_FOUND },
                )
            val vm = CollectionViewModel(SLUG, null, repository, waitlistMemory())

            vm.snapshot { appendScrollWhile { true } }

            // Page 0 answered; "ended" came from the next page's NOT_FOUND.
            assertEquals(listOf(SLUG to 0, SLUG to 1), repository.collectionRequests)
            assertTrue(vm.uiState.value.ended)
        }

    @Test
    fun `other failures are no ending - the list's own error and retry show`() =
        runViewModelTest {
            val failures =
                listOf(AppError.Network, AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400), AppError.Api("TEAPOT", null, 418))
            failures.forEach { error ->
                val vm =
                    CollectionViewModel(
                        SLUG,
                        null,
                        FakeTripListingRepository(collection = {
                            _,
                            _,
                            ->
                            AppResult.Failure(error)
                        }),
                        waitlistMemory(),
                    )

                vm.snapshot()

                assertFalse(vm.uiState.value.ended, "$error")
            }
        }

    @Test
    fun `a pull shows the indicator until the first page answers - a campaign live again is shown again`() =
        runViewModelTest {
            var answer: AppResult<CollectionDto> = NOT_FOUND
            val vm = CollectionViewModel(SLUG, null, FakeTripListingRepository(collection = { _, _ -> answer }), waitlistMemory())
            vm.snapshot()
            assertTrue(vm.uiState.value.ended)
            assertFalse(vm.uiState.value.refreshing, "the first load is no pull")

            answer = collectionPage(listOf(trip(1)))
            vm.refresh()
            assertTrue(vm.uiState.value.refreshing)
            val shown = vm.snapshot()

            assertEquals(listOf("trip-1"), shown.map { it.slug })
            assertFalse(vm.uiState.value.ended)
            assertFalse(vm.uiState.value.refreshing)
        }

    @Test
    fun `a pull that fails stops the indicator - unpublished since is ended`() =
        runViewModelTest {
            var answer: AppResult<CollectionDto> = collectionPage(listOf(trip(1)))
            val vm = CollectionViewModel(SLUG, null, FakeTripListingRepository(collection = { _, _ -> answer }), waitlistMemory())
            vm.snapshot()

            answer = AppResult.Failure(AppError.Network)
            vm.refresh()
            vm.snapshot()
            assertFalse(vm.uiState.value.refreshing)
            assertFalse(vm.uiState.value.ended)

            answer = NOT_FOUND
            vm.refresh()
            vm.snapshot()
            assertFalse(vm.uiState.value.refreshing)
            assertTrue(vm.uiState.value.ended)
        }

    /**
     * The list as shown; a failed page is the snapshot so far, as the screen would show it with its error. paging-testing
     * can leak its internal "return the snapshot" signal when the failure lands during [onePass] or on a cached flow's
     * reload; these tests read the view model's state, so that counts as "nothing shown".
     */
    private suspend fun CollectionViewModel.snapshot(onePass: suspend SnapshotLoader<TripCardDto>.() -> Unit = {}): List<TripCardDto> =
        try {
            trips.asSnapshot(onError = LoadErrorHandler { ErrorRecovery.RETURN_CURRENT_SNAPSHOT }, loadOperations = onePass)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (leaked: Exception) {
            // Only paging-testing's own internal signal (an internal class, so matched by name); anything else fails the test.
            if (leaked::class.simpleName != PAGING_TESTING_STUB) throw leaked
            emptyList()
        }

    private companion object {
        const val SLUG = "all-in-trips"
        const val PAGING_TESTING_STUB = "ReturnSnapshotStub"
        val NOT_FOUND = AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, "No such collection", 404))
    }
}
