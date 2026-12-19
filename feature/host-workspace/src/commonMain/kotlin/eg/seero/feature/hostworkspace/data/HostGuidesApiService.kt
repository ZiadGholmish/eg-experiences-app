package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.callApi
import eg.seero.feature.hostworkspace.model.AssignGuideRequest
import eg.seero.feature.hostworkspace.model.GuideReportReceiptDto
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentPageDto
import eg.seero.feature.hostworkspace.model.HostGuideDto
import eg.seero.feature.hostworkspace.model.HostGuideRatingDto
import eg.seero.feature.hostworkspace.model.RateGuideRequest
import eg.seero.feature.hostworkspace.model.ReportGuideRequest
import eg.seero.feature.hostworkspace.model.SeeroGuideOfferDto
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody

/**
 * The guides of a host's dates (HG-M1): `listDepartureGuides`, `assignDepartureGuide`, `removeDepartureGuide`,
 * `lookupGuide`, `listHostGuideAssignments`, `listAvailableSeeroGuides`, `rateGuideAssignment` and
 * `reportGuideAssignment`. [client] is core:network's host client (the host's bearer). Nothing is retried here.
 */
internal class HostGuidesApiService(
    private val client: HttpClient,
) {
    suspend fun departureGuides(departureId: String): AppResult<List<HostGuideAssignmentDto>> =
        callApi { client.get("host/departures/$departureId/guides") }

    suspend fun assign(
        departureId: String,
        request: AssignGuideRequest,
    ): AppResult<HostGuideAssignmentDto> = callApi { client.post("host/departures/$departureId/guides") { setBody(request) } }

    /** By the guide's id (not the assignment's); 204 also when nothing was live. */
    suspend fun remove(
        departureId: String,
        guideId: String,
    ): AppResult<Unit> = callApi { client.delete("host/departures/$departureId/guides/$guideId") }

    /** Exactly one of [code] and [phone]. */
    suspend fun lookup(
        code: String? = null,
        phone: String? = null,
    ): AppResult<List<HostGuideDto>> =
        callApi {
            client.get("host/guides/lookup") {
                code?.let { parameter("code", it) }
                phone?.let { parameter("phone", it) }
            }
        }

    suspend fun assignments(
        from: String,
        to: String,
        order: String,
        size: Int,
    ): AppResult<HostGuideAssignmentPageDto> =
        callApi {
            client.get("host/guide-assignments") {
                parameter("from", from)
                parameter("to", to)
                parameter("order", order)
                parameter("page", 0)
                parameter("size", size)
            }
        }

    suspend fun seeroGuides(departureId: String): AppResult<List<SeeroGuideOfferDto>> =
        callApi { client.get("host/departures/$departureId/seero-guides") }

    suspend fun rate(
        assignmentId: String,
        request: RateGuideRequest,
    ): AppResult<HostGuideRatingDto> = callApi { client.put("host/guide-assignments/$assignmentId/rating") { setBody(request) } }

    suspend fun report(
        assignmentId: String,
        request: ReportGuideRequest,
    ): AppResult<GuideReportReceiptDto> = callApi { client.post("host/guide-assignments/$assignmentId/reports") { setBody(request) } }
}
