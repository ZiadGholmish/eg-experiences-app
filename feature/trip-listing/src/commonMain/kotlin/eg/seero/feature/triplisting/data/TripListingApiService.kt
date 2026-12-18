package eg.seero.feature.triplisting.data

import eg.seero.core.catalog.data.TRIP_PAGE_SIZE
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.callApi
import eg.seero.feature.triplisting.model.CollectionDto
import eg.seero.feature.triplisting.model.TripCardPageDto
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart

/**
 * A Home row's "See all", the account's liked trips (MP-M1) and a campaign's page (MC-M1). `GET /trips` (the category page) is core:catalog's
 * `TripListApiService`, shared with Home (M4-M1c). Every request carries the signed-in account's token (core:network's
 * `seeroAuth`): "See all" needs none but gets `likedByMe` with it (MP-B1); liked trips need it.
 */
internal class TripListingApiService(
    private val client: HttpClient,
) {
    /**
     * `listHomeSectionTrips`: a page of the whole list one Home `trips` row is drawn from (its "See
     * all"), in the row's order. Carries no title: the row's travels with the navigation.
     */
    suspend fun sectionTrips(
        sectionId: String,
        page: Int = 0,
        size: Int = PAGE_SIZE,
    ): AppResult<TripCardPageDto> =
        callApi {
            client.get("home/sections/$sectionId/trips") {
                parameter("page", page)
                parameter("size", size)
            }
        }

    /**
     * `listMyLikedTrips` (MP-B1): a page of the trips the signed-in account liked, newest like first; every card says
     * `likedByMe: true`. UNAUTHORIZED when nobody is signed in.
     */
    suspend fun likedTrips(
        page: Int = 0,
        size: Int = PAGE_SIZE,
    ): AppResult<TripCardPageDto> =
        callApi {
            client.get("me/likes") {
                parameter("page", page)
                parameter("size", size)
            }
        }

    /**
     * `getCollection` (MC-B1): a campaign's header and a page of its trips, in the order staff put them. NOT_FOUND when
     * the slug is unknown or the campaign is not live (unpublished, not started, ended).
     */
    suspend fun collection(
        slug: String,
        page: Int = 0,
        size: Int = PAGE_SIZE,
    ): AppResult<CollectionDto> =
        callApi {
            // Encoded as one path segment: a Home banner's slug is server data, never checked against the slug rule here.
            client.get("collections/${slug.encodeURLPathPart()}") {
                parameter("page", page)
                parameter("size", size)
            }
        }

    companion object {
        /**
         * The one page size every trip list reads at (core:catalog's, where `GET /trips` lives since
         * M4-M1c), so a "See all" page lines up with the paging setup they share.
         */
        const val PAGE_SIZE = TRIP_PAGE_SIZE
    }
}
