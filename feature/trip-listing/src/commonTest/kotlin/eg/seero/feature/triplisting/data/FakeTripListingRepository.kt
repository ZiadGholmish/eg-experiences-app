package eg.seero.feature.triplisting.data

import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.FacetDto
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.MoneyDto
import eg.seero.feature.triplisting.model.CollectionDto
import eg.seero.feature.triplisting.model.TripCardPageDto

/**
 * Hand-written fake: each call answers from a lambda the test sets, and every request is
 * recorded so the test can assert what the view model asked for. Unset calls fail loudly with a
 * generic error rather than returning a default that could hide a wrong call.
 *
 * One fake per repository interface, in that feature's commonTest (split from feature:trips' fake, M3-M16: a fake
 * of a core:catalog type cannot live in core:testing, which may not depend on core:catalog).
 */
internal class FakeTripListingRepository(
    var listTrips: suspend (page: Int) -> AppResult<TripPageDto> = { unset() },
    /** The narrowed list (category page, search, a host's trips); defaults to [listTrips], which ignores the query. */
    var listFiltered: (suspend (query: TripQuery) -> AppResult<TripPageDto>)? = null,
    var sectionTrips: suspend (sectionId: String, page: Int) -> AppResult<TripCardPageDto> = { _, _ -> unset() },
    var likedTrips: suspend (page: Int) -> AppResult<TripCardPageDto> = { unset() },
    var collection: suspend (slug: String, page: Int) -> AppResult<CollectionDto> = { _, _ -> unset() },
) : TripListingRepository {
    val collectionRequests = mutableListOf<Pair<String, Int>>()

    override suspend fun collection(
        slug: String,
        page: Int,
    ): AppResult<CollectionDto> {
        collectionRequests += slug to page
        return collection.invoke(slug, page)
    }

    val likedRequests = mutableListOf<Int>()

    override suspend fun likedTrips(page: Int): AppResult<TripCardPageDto> {
        likedRequests += page
        return likedTrips.invoke(page)
    }

    val requestedPages = mutableListOf<Int>()
    val requestedQueries = mutableListOf<TripQuery>()
    val sectionRequests = mutableListOf<Pair<String, Int>>()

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

    override suspend fun sectionTrips(
        sectionId: String,
        page: Int,
    ): AppResult<TripCardPageDto> {
        sectionRequests += sectionId to page
        return sectionTrips.invoke(sectionId, page)
    }

    private companion object {
        fun unset(): AppResult.Failure = AppResult.Failure(AppError.Unknown("FakeTripListingRepository: call not stubbed"))
    }
}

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

    /** openapi `Collection` (MC-B1): a campaign's header with one page of its trips. */
    fun collectionPage(
        trips: List<TripCardDto>,
        page: Int = 0,
        totalPages: Int = 1,
        totalItems: Long = trips.size.toLong(),
        title: String = "Bus, guide and lunch, all in",
        text: String? = "Every trip here includes the bus from Cairo, a guide and lunch.",
        hero: ImageDto? = null,
    ) = AppResult.Success(
        CollectionDto(
            slug = "all-in-trips",
            title = title,
            text = text,
            hero = hero,
            shareUrl = "https://seero.eg/c/all-in-trips",
            trips = TripCardPageDto(items = trips, page = page, size = trips.size, totalItems = totalItems, totalPages = totalPages),
        ),
    )

    fun sectionPage(
        trips: List<TripCardDto>,
        page: Int = 0,
        totalPages: Int = 1,
        totalItems: Long = trips.size.toLong(),
    ) = AppResult.Success(
        TripCardPageDto(items = trips, page = page, size = trips.size, totalItems = totalItems, totalPages = totalPages),
    )

    /** The served chips (M4-B1): the four filters, then categories, as `listTrips` orders them. */
    fun facets(
        category: String? = null,
        filter: String? = null,
        arabic: Boolean = false,
    ): List<FacetDto> {
        fun t(
            ar: String,
            en: String,
        ) = if (arabic) ar else en
        val active = filter ?: "all"
        val filters =
            listOf(
                Triple("all", t("كل الرحلات", "All trips"), "apps") to 6,
                Triple("weekend", t("الويك إند", "Weekend"), "calendar_month") to 4,
                Triple("under_400", t("أقل من 400", "Under 400"), "sell") to 0,
                Triple("half_day", t("نص يوم", "Half day"), "schedule") to 1,
            ).map { (chip, count) ->
                FacetDto(
                    type = "filter",
                    key = chip.first,
                    label = chip.second,
                    icon = chip.third,
                    count = count,
                    selected =
                        chip.first == active,
                )
            }
        val categories =
            listOf(
                listOf("on_the_boat", t("في القارب", "On the boat"), "sailing", "primary"),
                listOf("birds", t("طيور", "Birds"), "flutter_dash", "secondary"),
            ).map { (key, label, icon, tone) ->
                FacetDto(type = "category", key = key, label = label, icon = icon, tone = tone, count = 3, selected = key == category)
            }
        return filters + categories
    }
}
