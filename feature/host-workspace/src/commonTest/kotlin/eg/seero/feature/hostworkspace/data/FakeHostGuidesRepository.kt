package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.result.AppResult
import eg.seero.feature.hostworkspace.model.GuideAssignmentKind
import eg.seero.feature.hostworkspace.model.GuideAssignmentStatus
import eg.seero.feature.hostworkspace.model.GuideRatingSummaryDto
import eg.seero.feature.hostworkspace.model.GuideReportReceiptDto
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.model.HostGuideDto
import eg.seero.feature.hostworkspace.model.HostGuideRatingDto
import eg.seero.feature.hostworkspace.model.HostMoneyDto
import eg.seero.feature.hostworkspace.model.SeeroGuideCardDto
import eg.seero.feature.hostworkspace.model.SeeroGuideOfferDto
import kotlinx.datetime.LocalDate

/** A hand-written fake of the guides' routes: each call answers from its lambda and is recorded. */
internal class FakeHostGuidesRepository(
    var departureGuides: (String) -> AppResult<List<HostGuideAssignmentDto>> = { AppResult.Success(sampleAssignments()) },
    var assign: (String, GuideAsk) -> AppResult<HostGuideAssignmentDto> = { _, ask ->
        AppResult.Success(sampleAssignment(id = "new", guide = sampleGuide(id = ask.guideId), status = GuideAssignmentStatus.PENDING))
    },
    var remove: (String, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) },
    var lookup: (GuideQuery) -> AppResult<List<HostGuideDto>> = { AppResult.Success(listOf(sampleGuide(id = "g9", name = "Karim Adel"))) },
    var yourGuides: (
        LocalDate,
    ) -> AppResult<List<HostGuideDto>> = { AppResult.Success(listOf(sampleGuide(id = "g8", name = "Mona Fathy"))) },
    var seeroGuides: (String) -> AppResult<List<SeeroGuideOfferDto>> = { AppResult.Success(sampleOffers()) },
    var rate: (String, Int, String?) -> AppResult<HostGuideRatingDto> = { _, stars, note ->
        AppResult.Success(HostGuideRatingDto(stars, note, "2026-11-23T10:00:00Z", "2026-11-30T10:00:00Z"))
    },
    var report: (String, String, String?) -> AppResult<GuideReportReceiptDto> = { id, reason, _ ->
        AppResult.Success(GuideReportReceiptDto("r1", id, reason, "OPEN", "2026-11-23T10:00:00Z"))
    },
) : HostGuidesRepository {
    val asked = mutableListOf<GuideAsk>()
    val removed = mutableListOf<String>()
    val lookups = mutableListOf<GuideQuery>()
    val ratings = mutableListOf<Triple<String, Int, String?>>()
    val reports = mutableListOf<Triple<String, String, String?>>()
    var listReads = 0
    var offerReads = 0

    override suspend fun departureGuides(departureId: String) = departureGuides.invoke(departureId).also { listReads++ }

    override suspend fun assign(
        departureId: String,
        ask: GuideAsk,
    ) = assign.invoke(departureId, ask).also { asked += ask }

    override suspend fun remove(
        departureId: String,
        guideId: String,
    ) = remove.invoke(departureId, guideId).also { removed += guideId }

    override suspend fun lookup(query: GuideQuery) = lookup.invoke(query).also { lookups += query }

    override suspend fun yourGuides(today: LocalDate) = yourGuides.invoke(today)

    override suspend fun seeroGuides(departureId: String) = seeroGuides.invoke(departureId).also { offerReads++ }

    override suspend fun rate(
        assignmentId: String,
        stars: Int,
        note: String?,
    ) = rate.invoke(assignmentId, stars, note).also { ratings += Triple(assignmentId, stars, note) }

    override suspend fun report(
        assignmentId: String,
        reason: String,
        note: String?,
    ) = report.invoke(assignmentId, reason, note).also { reports += Triple(assignmentId, reason, note) }
}

internal fun sampleGuide(
    id: String = "g1",
    name: String = "سلمى عادل",
    phone: String? = "01001234567",
    seeroGuide: Boolean = false,
) = HostGuideDto(id = id, name = name, phone = phone, city = "Alexandria", languages = listOf("ar", "en"), seeroGuide = seeroGuide)

internal fun sampleAssignment(
    id: String = "a1",
    guide: HostGuideDto = sampleGuide(),
    status: String = GuideAssignmentStatus.ACCEPTED,
    kind: String = GuideAssignmentKind.OWN,
    fee: HostMoneyDto? = HostMoneyDto(amount = 500, amountPiastres = 50000, currency = "EGP"),
    paidThroughSeero: Boolean = true,
    expiresAt: String? = null,
    respondedAt: String? = "2026-11-19T12:00:00Z",
    endedAt: String? = null,
    overlap: Boolean = false,
    rating: HostGuideRatingDto? = null,
) = HostGuideAssignmentDto(
    id = id,
    status = status,
    guide = guide,
    overlap = overlap,
    assignedAt = "2026-11-18T09:00:00Z",
    expiresAt = expiresAt,
    respondedAt = respondedAt,
    endedAt = endedAt,
    kind = kind,
    fee = fee,
    paidThroughSeero = paidThroughSeero,
    rating = rating,
)

/** Newest first, as the server lists them: a pending Seero guide (no phone yet), an accepted own guide, a declined one. */
internal fun sampleAssignments() =
    listOf(
        sampleAssignment(
            id = "a3",
            guide = sampleGuide(id = "g3", name = "Omar Nabil", phone = null, seeroGuide = true),
            status = GuideAssignmentStatus.PENDING,
            kind = GuideAssignmentKind.SEERO,
            fee = HostMoneyDto(amount = 1600, amountPiastres = 160000, currency = "EGP"),
            expiresAt = "2026-11-21T03:00:00Z",
            respondedAt = null,
        ),
        sampleAssignment(id = "a1"),
        sampleAssignment(
            id = "a2",
            guide = sampleGuide(id = "g2", name = "Hana Samir", phone = "01112223334"),
            status = GuideAssignmentStatus.DECLINED,
            fee = null,
            paidThroughSeero = false,
        ),
    )

internal fun sampleOffers() =
    listOf(
        SeeroGuideOfferDto(
            guide = SeeroGuideCardDto(id = "s1", name = "Youssef Kamal", city = "Kafr El Sheikh", languages = listOf("ar", "en", "fr")),
            dayRate = HostMoneyDto(amount = 800, amountPiastres = 80000, currency = "EGP"),
            days = 2,
            price = HostMoneyDto(amount = 1600, amountPiastres = 160000, currency = "EGP"),
            rating = GuideRatingSummaryDto(average = 4.6, count = 12),
        ),
        SeeroGuideOfferDto(
            guide = SeeroGuideCardDto(id = "s2", name = "نور حسن", city = "Cairo", languages = listOf("ar")),
            dayRate = HostMoneyDto(amount = 651, amountPiastres = 65050, currency = "EGP"),
            days = 1,
            price = HostMoneyDto(amount = 651, amountPiastres = 65050, currency = "EGP"),
        ),
    )
