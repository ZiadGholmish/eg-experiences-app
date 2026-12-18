package eg.seero.feature.host.data

import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.FacetDto
import eg.seero.core.catalog.model.HostListQuery
import eg.seero.core.catalog.model.HostPageDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.MoneyDto
import eg.seero.feature.host.model.HostProfileDto

/**
 * Hand-written fake: each call answers from a lambda the test sets, and every request is
 * recorded so the test can assert what the view model asked for. Unset calls fail loudly with a
 * generic error rather than returning a default that could hide a wrong call.
 *
 * One fake per repository interface, in that feature's commonTest (split from feature:trips' fake, M3-M16: a fake
 * of a core:catalog type cannot live in core:testing, which may not depend on core:catalog).
 */
internal class FakeHostRepository(
    var listTrips: suspend (page: Int) -> AppResult<TripPageDto> = { unset() },
    /** The narrowed list (category page, search, a host's trips); defaults to [listTrips], which ignores the query. */
    var listFiltered: (suspend (query: TripQuery) -> AppResult<TripPageDto>)? = null,
    var hostBySlug: suspend (slug: String) -> AppResult<HostProfileDto> = { unset() },
    /** The hosts directory (MV-M1): one page of `GET /hosts` for a query and page. */
    var listHosts: suspend (query: HostListQuery, page: Int) -> AppResult<HostPageDto> = { _, _ -> unset() },
    /** The directory's kind-of-trip chips (MV-M1). */
    var tripCategories: suspend () -> AppResult<List<FacetDto>> = { AppResult.Success(emptyList()) },
) : HostRepository {
    val requestedPages = mutableListOf<Int>()
    val requestedQueries = mutableListOf<TripQuery>()
    val hostReads = mutableListOf<String>()
    val hostRequests = mutableListOf<HostListRequest>()
    var categoryReads = 0

    override suspend fun listTrips(
        page: Int,
        category: String?,
        filter: String?,
        q: String?,
        host: String?,
    ): AppResult<TripPageDto> {
        val query = TripQuery(page, category, filter, q, host)
        requestedPages += page
        requestedQueries += query
        return listFiltered?.invoke(query) ?: listTrips.invoke(page)
    }

    override suspend fun listHosts(
        query: HostListQuery,
        page: Int,
        size: Int,
    ): AppResult<HostPageDto> {
        hostRequests += HostListRequest(query, page, size)
        return listHosts.invoke(query, page)
    }

    override suspend fun tripCategories(): AppResult<List<FacetDto>> {
        categoryReads++
        return tripCategories.invoke()
    }

    override suspend fun hostBySlug(slug: String): AppResult<HostProfileDto> {
        hostReads += slug
        return hostBySlug.invoke(slug)
    }

    private companion object {
        fun unset(): AppResult.Failure = AppResult.Failure(AppError.Unknown("FakeHostRepository: call not stubbed"))
    }
}

/** One `GET /hosts` call as the fake saw it (MV-M1). */
internal data class HostListRequest(
    val query: HostListQuery,
    val page: Int,
    val size: Int,
)

/** One `GET /trips` call as the fake saw it. */
internal data class TripQuery(
    val page: Int,
    val category: String? = null,
    val filter: String? = null,
    val q: String? = null,
    val host: String? = null,
)

/**
 * Test data in the contract's shapes. Copy is Arabic because Arabic is what most users
 * see. No image URLs: a screenshot must not depend on whether a local MinIO happens to be running.
 */
internal object TripFixtures {
    fun trip(
        n: Int,
        title: String = "رحلة رقم $n",
        priceEgp: Long = 450,
        durationLabel: String = "05:00 → 22:00",
        badge: BadgeDto? = null,
        nextDeparture: NextDepartureDto? = null,
        nights: Int = 0,
    ) = TripCardDto(
        slug = "trip-$n",
        title = title,
        durationLabel = durationLabel,
        nights = nights,
        price = MoneyDto(amount = priceEgp, currencyCode = "EGP"),
        badge = badge,
        nextDeparture = nextDeparture,
    )

    fun page(
        trips: List<TripCardDto>,
        page: Int = 0,
        totalPages: Int = 1,
        facets: List<FacetDto> = emptyList(),
        totalItems: Long = trips.size.toLong(),
    ) = AppResult.Success(
        TripPageDto(items = trips, page = page, size = trips.size, totalItems = totalItems, totalPages = totalPages, facets = facets),
    )
}
