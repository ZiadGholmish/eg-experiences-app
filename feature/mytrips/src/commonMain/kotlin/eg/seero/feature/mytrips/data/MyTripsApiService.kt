package eg.seero.feature.mytrips.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.Conditional
import eg.seero.core.network.PageDto
import eg.seero.core.network.callApi
import eg.seero.core.network.callApiConditional
import eg.seero.core.network.ifNoneMatch
import eg.seero.feature.mytrips.model.MyTicketCodeDto
import eg.seero.feature.mytrips.model.MyWaitlistEntryDto
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.json.JsonObject

/**
 * openapi `listMyBookings`, `listMyWaitlist` (M3-B1) and, since MO-M2, `getBookingTicket` for the codes fetched ahead. All
 * need the signed-in token, which core:network's session adds to every request.
 */
internal class MyTripsApiService(
    private val client: HttpClient,
) {
    /**
     * [status] is the contract's `upcoming` or `past`. The items come as the server sent them (openapi `Booking`
     * objects), so the phone keeps them whole for offline use (MO-M1). [etag] is the page's tag kept with it: the
     * server answers 304 while nothing on the page changed (MO-B1).
     */
    suspend fun bookings(
        status: String,
        page: Int,
        size: Int = PAGE_SIZE,
        etag: String? = null,
    ): AppResult<Conditional<PageDto<JsonObject>>> =
        callApiConditional {
            client.get("me/bookings") {
                parameter("status", status)
                parameter("page", page)
                parameter("size", size)
                ifNoneMatch(etag)
            }
        }

    suspend fun waitlist(): AppResult<List<MyWaitlistEntryDto>> = callApi { client.get("me/waitlist") }

    /**
     * `getBookingTicket` for [ref], fetched ahead of the trip (MO-M2; the contract asks clients to, for CONFIRMED bookings
     * departing within 7 days). [etag] is the kept code's tag: 304 while the code is unchanged; a new tag is a new code (a
     * refund re-issues it). 409 / 404: the booking has no code (any more).
     */
    suspend fun ticket(
        ref: String,
        etag: String?,
    ): AppResult<Conditional<MyTicketCodeDto>> =
        callApiConditional {
            client.get("bookings/$ref/ticket") { ifNoneMatch(etag) }
        }

    companion object {
        /** The contract's default page size (1..50). */
        const val PAGE_SIZE = 20

        /** The contract's largest page (`size` maximum): Upcoming is read whole in as few requests as possible. */
        const val MAX_PAGE_SIZE = 50
    }
}
