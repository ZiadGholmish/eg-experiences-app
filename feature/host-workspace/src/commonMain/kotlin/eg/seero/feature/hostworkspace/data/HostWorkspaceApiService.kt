package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.withoutAuth
import eg.seero.core.network.callApi
import eg.seero.feature.hostworkspace.model.BoardRequest
import eg.seero.feature.hostworkspace.model.BoardingDto
import eg.seero.feature.hostworkspace.model.BroadcastReceiptDto
import eg.seero.feature.hostworkspace.model.BroadcastRequest
import eg.seero.feature.hostworkspace.model.GroupLinkRequest
import eg.seero.feature.hostworkspace.model.GroupLinkSendReceiptDto
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureSummaryDto
import eg.seero.feature.hostworkspace.model.HostMeDto
import eg.seero.feature.hostworkspace.model.HostPayoutPageDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import eg.seero.feature.hostworkspace.model.HostTokensDto
import eg.seero.feature.hostworkspace.model.ManualBookingRequest
import eg.seero.feature.hostworkspace.model.PasswordChangeRequest
import eg.seero.feature.hostworkspace.model.PasswordSignInDto
import eg.seero.feature.hostworkspace.model.PasswordSignInRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.encodeURLPathPart

/**
 * Host mode's operations of openapi (M5-B0…B3): `signInWithPassword`, `changePassword`, `getHostMe`,
 * `listHostDepartures`, `getHostDeparture`, `broadcastToDeparture`, `createManualBooking`, `markManualBookingPaid`, and
 * (M5-B6) `boardTraveller` and `undoBoarding`, (M6-M2) `getHostStatement` and `listHostPayouts`, and (MW2-M1)
 * `setGroupLink`, `removeGroupLink` and `sendGroupLink`.
 * [client] is core:network's host client: the host's bearer, never the traveller's. Refresh and sign-out belong to
 * `HostSession`. Nothing here is retried on its own; `X-Requested-With` is never sent, so the server always takes the
 * body path for the refresh token.
 */
internal class HostWorkspaceApiService(
    private val client: HttpClient,
) {
    /** Without a token: this is how one is obtained. */
    suspend fun signIn(request: PasswordSignInRequest): AppResult<PasswordSignInDto> =
        callApi {
            client.post("auth/password") {
                withoutAuth()
                setBody(request)
            }
        }

    /** With the change token in the body, not as a bearer: it opens no other route. */
    suspend fun changePassword(request: PasswordChangeRequest): AppResult<HostTokensDto> =
        callApi {
            client.post("auth/password/change") {
                withoutAuth()
                setBody(request)
            }
        }

    suspend fun me(): AppResult<HostMeDto> = callApi { client.get("host/me") }

    /** [from] null: the server's today in Cairo. */
    suspend fun departures(from: String? = null): AppResult<List<HostDepartureSummaryDto>> =
        callApi { client.get("host/departures") { from?.let { parameter("from", it) } } }

    suspend fun departure(id: String): AppResult<HostDepartureDto> = callApi { client.get("host/departures/$id") }

    suspend fun broadcast(
        departureId: String,
        message: String,
        pickupId: String? = null,
    ): AppResult<BroadcastReceiptDto> =
        callApi { client.post("host/departures/$departureId/broadcast") { setBody(BroadcastRequest(message, pickupId)) } }

    /** [idempotencyKey]: one per booking the host means to enter, the same on every retry of it (see the repository). */
    suspend fun createManualBooking(
        departureId: String,
        idempotencyKey: String,
        request: ManualBookingRequest,
    ): AppResult<HostDepartureDto> =
        callApi {
            client.post("host/departures/$departureId/manual-bookings") {
                header(IDEMPOTENCY_KEY, idempotencyKey)
                setBody(request)
            }
        }

    suspend fun markPaid(
        departureId: String,
        bookingId: String,
    ): AppResult<HostDepartureDto> = callApi { client.post("host/departures/$departureId/manual-bookings/$bookingId/paid") }

    /** [idempotencyKey]: one per scan, the same on a retry of that scan (see HostScanViewModel). */
    suspend fun board(
        departureId: String,
        idempotencyKey: String,
        request: BoardRequest,
    ): AppResult<BoardingDto> =
        callApi {
            client.post("host/departures/$departureId/board") {
                header(IDEMPOTENCY_KEY, idempotencyKey)
                setBody(request)
            }
        }

    /** 204 whether or not it was boarded. [ref] comes from the server's answer, escaped all the same. */
    suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit> = callApi { client.delete("host/departures/$departureId/board/${ref.encodeURLPathPart()}") }

    /** Saves the date's WhatsApp group link (sends nothing); the answer is the manifest with it. */
    suspend fun setGroupLink(
        departureId: String,
        url: String,
    ): AppResult<HostDepartureDto> = callApi { client.put("host/departures/$departureId/group-link") { setBody(GroupLinkRequest(url)) } }

    /** 204 whether or not the date had one. */
    suspend fun removeGroupLink(departureId: String): AppResult<Unit> = callApi { client.delete("host/departures/$departureId/group-link") }

    /** [idempotencyKey]: one per press of "Send", the same on a "Try again" after no answer (see the view model). */
    suspend fun sendGroupLink(
        departureId: String,
        idempotencyKey: String,
    ): AppResult<GroupLinkSendReceiptDto> =
        callApi {
            client.post("host/departures/$departureId/group-link/send") { header(IDEMPOTENCY_KEY, idempotencyKey) }
        }

    /** [period] `YYYY-MM`, a Cairo month; null: the server's this month (the app never guesses it from the device clock). */
    suspend fun statement(period: String? = null): AppResult<HostStatementDto> =
        callApi { client.get("host/statement") { period?.let { parameter("period", it) } } }

    suspend fun payouts(
        page: Int,
        size: Int,
    ): AppResult<HostPayoutPageDto> =
        callApi {
            client.get("host/payouts") {
                parameter("page", page)
                parameter("size", size)
            }
        }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
