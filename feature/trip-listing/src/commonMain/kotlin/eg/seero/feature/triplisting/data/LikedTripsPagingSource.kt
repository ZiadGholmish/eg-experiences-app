package eg.seero.feature.triplisting.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import eg.seero.core.catalog.data.AppErrorException
import eg.seero.core.catalog.data.FIRST_PAGE
import eg.seero.core.catalog.data.tripCardPage
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.common.result.AppResult
import eg.seero.feature.triplisting.model.TripCardPageDto

/** `GET /me/likes` (MP-M1), newest like first. [onFirstPage] hears each page-0 answer (for the list's total). */
internal class LikedTripsPagingSource(
    private val repository: TripListingRepository,
    private val onFirstPage: (AppResult<TripCardPageDto>) -> Unit = {},
) : PagingSource<Int, TripCardDto>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, TripCardDto> {
        val page = params.key ?: FIRST_PAGE
        val result = repository.likedTrips(page = page)
        if (page == FIRST_PAGE) onFirstPage(result)
        return when (result) {
            is AppResult.Success -> tripCardPage(result.data.items, page, result.data.totalPages)
            is AppResult.Failure -> LoadResult.Error(AppErrorException(result.error))
        }
    }

    override fun getRefreshKey(state: PagingState<Int, TripCardDto>): Int? = null
}
