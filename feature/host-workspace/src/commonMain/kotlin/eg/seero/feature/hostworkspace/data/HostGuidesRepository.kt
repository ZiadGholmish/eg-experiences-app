package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.result.AppResult
import eg.seero.feature.hostworkspace.model.AssignGuideRequest
import eg.seero.feature.hostworkspace.model.GuideAssignmentKind
import eg.seero.feature.hostworkspace.model.GuideReportReceiptDto
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.model.HostGuideDto
import eg.seero.feature.hostworkspace.model.HostGuideRatingDto
import eg.seero.feature.hostworkspace.model.RateGuideRequest
import eg.seero.feature.hostworkspace.model.ReportGuideRequest
import eg.seero.feature.hostworkspace.model.SeeroGuideOfferDto
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** What the host asks for (`assignDepartureGuide`), as the screen has it. */
internal sealed interface GuideAsk {
    val guideId: String

    /**
     * The host's own guide. [feePiastres] null: no fee (then nothing is paid through Seero). [inviteCode]: the code the
     * guide was found by, sent so an approved Seero guide can still be asked as the host's own (MGP-B1 option a).
     */
    data class Own(
        override val guideId: String,
        val feePiastres: Long? = null,
        val paidThroughSeero: Boolean = false,
        val inviteCode: String? = null,
    ) : GuideAsk

    /** A Seero guide at the day rate the host was shown ([expectedDayRatePiastres], null when the server sent none). */
    data class Seero(
        override val guideId: String,
        val expectedDayRatePiastres: Long?,
    ) : GuideAsk
}

/** How "Find a guide" searches (`lookupGuide`): exactly one of the two. */
internal sealed interface GuideQuery {
    data class Code(
        val code: String,
    ) : GuideQuery

    data class Phone(
        val phone: String,
    ) : GuideQuery
}

/** The guides of a host's dates (HG-M1): the `/api/v1/host/…guide…` routes, on host mode's own client. */
internal interface HostGuidesRepository {
    suspend fun departureGuides(departureId: String): AppResult<List<HostGuideAssignmentDto>>

    suspend fun assign(
        departureId: String,
        ask: GuideAsk,
    ): AppResult<HostGuideAssignmentDto>

    suspend fun remove(
        departureId: String,
        guideId: String,
    ): AppResult<Unit>

    suspend fun lookup(query: GuideQuery): AppResult<List<HostGuideDto>>

    /**
     * The host's own guides asked before ("Your guides" quick picks): OWN requests on the host's dates from
     * [YOUR_GUIDES_PAST_DAYS] before [today] to [YOUR_GUIDES_COMING_DAYS] after it, latest first, one per guide.
     * A guide the host only had as a Seero guide is left out: asking them as OWN needs their code.
     */
    suspend fun yourGuides(today: LocalDate): AppResult<List<HostGuideDto>>

    suspend fun seeroGuides(departureId: String): AppResult<List<SeeroGuideOfferDto>>

    suspend fun rate(
        assignmentId: String,
        stars: Int,
        note: String?,
    ): AppResult<HostGuideRatingDto>

    suspend fun report(
        assignmentId: String,
        reason: String,
        note: String?,
    ): AppResult<GuideReportReceiptDto>
}

internal class DefaultHostGuidesRepository(
    private val api: HostGuidesApiService,
) : HostGuidesRepository {
    override suspend fun departureGuides(departureId: String) = api.departureGuides(departureId)

    override suspend fun assign(
        departureId: String,
        ask: GuideAsk,
    ): AppResult<HostGuideAssignmentDto> =
        api.assign(
            departureId,
            when (ask) {
                is GuideAsk.Own ->
                    AssignGuideRequest(
                        guideId = ask.guideId,
                        kind = GuideAssignmentKind.OWN,
                        feePiastres = ask.feePiastres,
                        // With no fee nothing is paid through Seero, and `true` would be refused: say it only with a fee.
                        paidThroughSeero = ask.feePiastres?.let { ask.paidThroughSeero },
                        inviteCode = ask.inviteCode,
                    )
                is GuideAsk.Seero ->
                    AssignGuideRequest(
                        guideId = ask.guideId,
                        kind = GuideAssignmentKind.SEERO,
                        expectedDayRatePiastres = ask.expectedDayRatePiastres,
                    )
            },
        )

    override suspend fun remove(
        departureId: String,
        guideId: String,
    ) = api.remove(departureId, guideId)

    override suspend fun lookup(query: GuideQuery): AppResult<List<HostGuideDto>> =
        when (query) {
            is GuideQuery.Code -> api.lookup(code = query.code)
            is GuideQuery.Phone -> api.lookup(phone = query.phone)
        }

    override suspend fun yourGuides(today: LocalDate): AppResult<List<HostGuideDto>> {
        val from = today.minus(DatePeriod(days = YOUR_GUIDES_PAST_DAYS))
        val to = today.plus(DatePeriod(days = YOUR_GUIDES_COMING_DAYS))
        return when (val result = api.assignments(from.toString(), to.toString(), ORDER_LATEST_FIRST, YOUR_GUIDES_PAGE)) {
            is AppResult.Failure -> result
            is AppResult.Success ->
                AppResult.Success(
                    result.data.items
                        .filter { it.kind == GuideAssignmentKind.OWN }
                        .map { it.guide }
                        .distinctBy { it.id },
                )
        }
    }

    override suspend fun seeroGuides(departureId: String) = api.seeroGuides(departureId)

    override suspend fun rate(
        assignmentId: String,
        stars: Int,
        note: String?,
    ) = api.rate(assignmentId, RateGuideRequest(stars, note))

    override suspend fun report(
        assignmentId: String,
        reason: String,
        note: String?,
    ) = api.report(assignmentId, ReportGuideRequest(reason, note))

    companion object {
        /**
         * Together with [YOUR_GUIDES_COMING_DAYS] one window inside the route's 366-day limit: mostly the past, where the
         * guides who already worked for the host are, and the coming weeks.
         */
        const val YOUR_GUIDES_PAST_DAYS = 300
        const val YOUR_GUIDES_COMING_DAYS = 60

        /** The route's largest page: the latest 50 requests are plenty for a handful of quick picks. */
        const val YOUR_GUIDES_PAGE = 50
        private const val ORDER_LATEST_FIRST = "desc"
    }
}
