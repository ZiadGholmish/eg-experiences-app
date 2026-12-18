package eg.seero.core.catalog.data

import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.callApi
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/**
 * `GET /trips`, the public catalogue list, read by Home's "All trips" (feature:home), the category
 * page and search (feature:trip-listing, feature:search). One owner here, so the two features do not each send it (M4-M1c).
 * Needs no token (a trip link dropped into a social post is opened cold by someone with no account), but carries the
 * signed-in account's when there is one, as every request does (core:network's `seeroAuth`): the cards then say
 * `likedByMe` (MP-B1). A bad token is served as a guest's, never refused.
 */
internal class TripListApiService(
    private val client: HttpClient,
) {
    /**
     * `listTrips`: one page of the catalogue, narrowed by at most one [category] key and one [filter]
     * value, and by the search text [q] (M4-M3). A null one is left out of the query (the contract's
     * "clear"), never sent empty.
     *
     * [q] goes as the user typed it (Ktor URL-encodes it): the server folds Arabic spelling, case and
     * digits itself, and does so for both languages whatever `Accept-Language` is.
     *
     * [host] (M4-B7) is a host's public slug: only that host's trips, the host page's list. A slug with
     * no public profile is answered NOT_FOUND, never an empty page.
     */
    suspend fun listTrips(
        page: Int = 0,
        size: Int = PAGE_SIZE,
        category: String? = null,
        filter: String? = null,
        q: String? = null,
        host: String? = null,
    ): AppResult<TripPageDto> =
        callApi {
            client.get("trips") {
                // Ktor's `parameter` skips a null value, so a cleared choice is simply absent.
                parameter("category", category)
                parameter("filter", filter)
                parameter("q", q)
                parameter("host", host)
                parameter("page", page)
                parameter("size", size)
            }
        }

    companion object {
        const val PAGE_SIZE = TRIP_PAGE_SIZE
    }
}

/**
 * Matches the backend's `@PageableDefault(size = 20)`, inside both list endpoints' 1..50. Every page of
 * every trip list (here, and feature:trip-listing's "See all") is read at this one size, so page numbers line
 * up (see `TripPagingSources`).
 */
const val TRIP_PAGE_SIZE = 20
