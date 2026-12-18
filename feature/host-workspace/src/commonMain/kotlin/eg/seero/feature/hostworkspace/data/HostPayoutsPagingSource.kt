package eg.seero.feature.hostworkspace.data

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.hostworkspace.model.HostPayoutDto

/** `listHostPayouts` pages at this size (its maximum is 50); a host is paid after each trip, so one page is months. */
internal const val PAYOUT_PAGE_SIZE = 20
private const val FIRST_PAGE = 0

/**
 * As the other paged lists (`HostPagingConfig`): every page at the one size the source sends, so Paging's default first
 * load of three pages never goes out, and the next page is asked for within half a page of the end. No placeholders.
 */
internal val PayoutPagingConfig =
    PagingConfig(
        pageSize = PAYOUT_PAGE_SIZE,
        prefetchDistance = PAYOUT_PAGE_SIZE / 2,
        initialLoadSize = PAYOUT_PAGE_SIZE,
        enablePlaceholders = false,
    )

/** A failed page, carrying the [AppError] so the screen can tell no network from the rest (Paging takes a Throwable). */
internal class PayoutLoadException(
    val error: AppError,
) : Exception(error.toString())

/** The host's payouts (M6-M2), newest sent first, from page 0. Keys are the server's page numbers. */
internal class HostPayoutsPagingSource(
    private val repository: HostWorkspaceRepository,
) : PagingSource<Int, HostPayoutDto>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, HostPayoutDto> {
        val page = params.key ?: FIRST_PAGE
        return when (val result = repository.payouts(page = page, size = PAYOUT_PAGE_SIZE)) {
            is AppResult.Success ->
                LoadResult.Page(
                    data = result.data.items,
                    prevKey = null,
                    // None past the last page, and none after an empty one, so a wrong total cannot keep it asking.
                    nextKey = if (result.data.items.isNotEmpty() && page + 1 < result.data.totalPages) page + 1 else null,
                )
            is AppResult.Failure -> LoadResult.Error(PayoutLoadException(result.error))
        }
    }

    // A refresh starts over at the top: newest first.
    override fun getRefreshKey(state: PagingState<Int, HostPayoutDto>): Int? = null
}
