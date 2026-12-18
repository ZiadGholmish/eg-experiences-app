package eg.seero.feature.triplisting.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import eg.seero.core.catalog.data.AppErrorException
import eg.seero.core.catalog.data.FIRST_PAGE
import eg.seero.core.catalog.data.tripCardPage
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.common.result.AppResult
import eg.seero.feature.triplisting.model.CollectionDto

/**
 * `GET /collections/{slug}` (MC-M1): a campaign's trips, in the order staff put them. [onAnswer] hears every page's
 * answer with its page number: page 0 carries the header the screen draws, and a NOT_FOUND on any page means the
 * campaign stopped being live (the view model shows "ended" rather than a retry that would fail forever).
 */
internal class CollectionTripsPagingSource(
    private val repository: TripListingRepository,
    private val slug: String,
    private val onAnswer: (page: Int, result: AppResult<CollectionDto>) -> Unit = { _, _ -> },
) : PagingSource<Int, TripCardDto>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, TripCardDto> {
        val page = params.key ?: FIRST_PAGE
        val result = repository.collection(slug = slug, page = page)
        onAnswer(page, result)
        return when (result) {
            is AppResult.Success -> tripCardPage(result.data.trips.items, page, result.data.trips.totalPages)
            is AppResult.Failure -> LoadResult.Error(AppErrorException(result.error))
        }
    }

    override fun getRefreshKey(state: PagingState<Int, TripCardDto>): Int? = null
}
