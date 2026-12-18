package eg.seero.feature.triplisting.data

import eg.seero.core.catalog.data.TripCardCache
import eg.seero.core.catalog.data.TripListRepository
import eg.seero.core.common.result.AppResult
import eg.seero.feature.triplisting.model.CollectionDto
import eg.seero.feature.triplisting.model.TripCardPageDto

/**
 * The trip lists' data: `listTrips` (`GET /trips`, the category page) comes from core:catalog's
 * [TripListRepository], which Home's repository extends too. An interface so view-model tests can hand in a
 * fake (the project uses hand-written fakes, no mocking library).
 */
internal interface TripListingRepository : TripListRepository {
    /** One page of a Home `trips` row's whole list (its "See all"). */
    suspend fun sectionTrips(
        sectionId: String,
        page: Int,
    ): AppResult<TripCardPageDto>

    /** One page of the signed-in account's liked trips (MP-M1), newest like first. */
    suspend fun likedTrips(page: Int): AppResult<TripCardPageDto>

    /** A campaign's header and one page of its trips (MC-M1); NOT_FOUND once it is not live. */
    suspend fun collection(
        slug: String,
        page: Int,
    ): AppResult<CollectionDto>
}

/**
 * A pass-through to [api], with `GET /trips` from [lists]. Every card loaded lands in the app's one [cards]
 * cache, so a trip opened from a list is text-first on its page.
 */
internal class DefaultTripListingRepository(
    private val api: TripListingApiService,
    private val lists: TripListRepository,
    private val cards: TripCardCache,
) : TripListingRepository,
    TripListRepository by lists {
    // A "See all" list's cards are remembered too, so a trip opened from it is text-first as well.
    override suspend fun sectionTrips(
        sectionId: String,
        page: Int,
    ): AppResult<TripCardPageDto> =
        api.sectionTrips(sectionId = sectionId, page = page).also { result ->
            if (result is AppResult.Success) cards.remember(result.data.items)
        }

    // Remembered too: text-first trip pages, and (through the cache) every screen's heart (MP-M1).
    override suspend fun likedTrips(page: Int): AppResult<TripCardPageDto> =
        api.likedTrips(page = page).also { result ->
            if (result is AppResult.Success) cards.remember(result.data.items)
        }

    // Remembered too: a trip opened from a campaign is text-first on its page.
    override suspend fun collection(
        slug: String,
        page: Int,
    ): AppResult<CollectionDto> =
        api.collection(slug = slug, page = page).also { result ->
            if (result is AppResult.Success) cards.remember(result.data.trips.items)
        }
}
