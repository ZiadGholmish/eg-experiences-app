package eg.seero.feature.guide.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.model.BoardedByDto
import eg.seero.feature.guide.model.GuideAssignmentDepartureDto
import eg.seero.feature.guide.model.GuideAssignmentDto
import eg.seero.feature.guide.model.GuideAssignmentHostDto
import eg.seero.feature.guide.model.GuideAssignmentTripDto
import eg.seero.feature.guide.model.GuideBoardedBookingDto
import eg.seero.feature.guide.model.GuideBoardingDto
import eg.seero.feature.guide.model.GuideDepartureDto
import eg.seero.feature.guide.model.GuideDepartureTripDto
import eg.seero.feature.guide.model.GuideGroupLinkDto
import eg.seero.feature.guide.model.GuideMeetingPointDto
import eg.seero.feature.guide.model.GuideTravellerDto
import kotlinx.coroutines.flow.MutableStateFlow

/** A hand-written [GuideWorkRepository]: each call answers from its lambda and is recorded. */
internal class FakeGuideWorkRepository(
    var assignments: suspend () -> AppResult<List<GuideAssignmentDto>> = { AppResult.Success(emptyList()) },
    var accept: suspend (String) -> AppResult<GuideAssignmentDto> = { AppResult.Success(sampleAssignment(id = it, status = "ACCEPTED")) },
    var decline: suspend (String) -> AppResult<GuideAssignmentDto> = { AppResult.Success(sampleAssignment(id = it, status = "DECLINED")) },
    var withdraw: suspend (
        String,
    ) -> AppResult<GuideAssignmentDto> = { AppResult.Success(sampleAssignment(id = it, status = "WITHDRAWN")) },
    var departure: suspend (String) -> AppResult<GuideDepartureDto> = { AppResult.Success(sampleDeparture()) },
    var board: suspend (String, String, BoardingScan) -> AppResult<GuideBoardingDto> = { _, _, _ -> AppResult.Success(sampleBoarding()) },
    var undo: suspend (String, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) },
) : GuideWorkRepository {
    val signedOutState = MutableStateFlow(false)
    override val signedOut = signedOutState
    override var currentSignIn: Long = 1L

    val calls = mutableListOf<String>()
    val boardCalls = mutableListOf<Triple<String, String, BoardingScan>>()

    override suspend fun assignments() = assignments.invoke().also { calls += "assignments" }

    override suspend fun accept(assignmentId: String) = accept.invoke(assignmentId).also { calls += "accept $assignmentId" }

    override suspend fun decline(assignmentId: String) = decline.invoke(assignmentId).also { calls += "decline $assignmentId" }

    override suspend fun withdraw(assignmentId: String) = withdraw.invoke(assignmentId).also { calls += "withdraw $assignmentId" }

    override suspend fun departure(departureId: String) = departure.invoke(departureId).also { calls += "departure $departureId" }

    override suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<GuideBoardingDto> {
        boardCalls += Triple(departureId, idempotencyKey, scan)
        return board.invoke(departureId, idempotencyKey, scan)
    }

    override suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ) = undo.invoke(departureId, ref).also { calls += "undo $ref" }
}

internal fun apiError(
    code: String,
    reason: String? = null,
    status: Int = 409,
) = AppError.Api(code = code, message = null, httpStatus = status, reason = reason)

internal fun sampleAssignment(
    id: String = "a1",
    status: String = "PENDING",
    departureId: String = "d1",
    date: String = "2026-12-20",
    startsAt: String = "2026-12-20T05:00:00+02:00",
    endsAt: String = "2026-12-20T22:00:00+02:00",
    expiresAt: String? = "2026-12-12T10:00:00+02:00",
    withdrawUntil: String = "2026-12-19T05:00:00+02:00",
    calledOff: Boolean = false,
    title: String = "Burullus at dawn",
) = GuideAssignmentDto(
    id = id,
    status = status,
    departure = GuideAssignmentDepartureDto(departureId, date, date, startsAt, endsAt, calledOff),
    trip = GuideAssignmentTripDto("burullus-dawn", title),
    host = GuideAssignmentHostDto("Ashraf El Bahr", "+201001234567"),
    assignedAt = "2026-12-10T10:00:00+02:00",
    expiresAt = expiresAt,
    withdrawUntil = withdrawUntil,
)

internal fun sampleTraveller(
    ref: String = "BRL-7K4M2X9P",
    name: String = "Mona Saeed",
    phone: String? = "+201001112223",
    boardedAt: String? = null,
    boardedBy: BoardedByDto? = null,
    note: String? = null,
    partySize: Int = 2,
) = GuideTravellerDto(ref, name, phone, partySize, boardedAt, boardedBy, note)

internal fun sampleDeparture(
    status: String = "OPEN",
    bookings: List<GuideTravellerDto> =
        listOf(
            sampleTraveller(),
            sampleTraveller(
                ref = "BRL-3N8Q5W2R",
                name = "Karim Fawzy",
                phone = "+201223334445",
                boardedAt = "2026-12-20T04:52:00+02:00",
                boardedBy = BoardedByDto("GUIDE", "Menna Hassan"),
                note = "Two kids, one stroller.",
                partySize = 4,
            ),
            sampleTraveller(
                ref = "BRL-9T2V6Y4K",
                name = "Hoda Ali",
                phone = "+201556667778",
                boardedAt = "2026-12-20T04:47:00+02:00",
                boardedBy = BoardedByDto("HOST"),
                partySize = 1,
            ),
        ),
    groupLink: GuideGroupLinkDto? = GuideGroupLinkDto("https://chat.whatsapp.com/AbCdEf123"),
    phonesShownFrom: String = "2026-12-19T00:00:00+02:00",
    phonesShownUntil: String = "2026-12-20T22:00:00+02:00",
    meetingPoint: GuideMeetingPointDto? =
        GuideMeetingPointDto(
            placeName = "Sidi Gaber station",
            city = "Alexandria",
            timeLocal = "05:00",
            arriveBy = "04:45",
            whereToStand = "By the main gate, under the clock.",
        ),
) = GuideDepartureDto(
    id = "d1",
    assignmentId = "a1",
    date = "2026-12-20",
    dayLabel = "Sun 20 Dec",
    status = status,
    startsAt = "2026-12-20T05:00:00+02:00",
    endsAt = "2026-12-20T22:00:00+02:00",
    lastDay = "2026-12-20",
    departTime = "05:00",
    returnTime = "22:00",
    trip = GuideDepartureTripDto("burullus-dawn", "Burullus at dawn", 0),
    meetingPoint = meetingPoint,
    host = GuideAssignmentHostDto("Ashraf El Bahr", "+201001234567"),
    seatsBooked = bookings.sumOf { it.partySize },
    bookingsBoarded = bookings.count { it.boardedAt != null },
    seatsBoarded = bookings.filter { it.boardedAt != null }.sumOf { it.partySize },
    phonesShownFrom = phonesShownFrom,
    phonesShownUntil = phonesShownUntil,
    groupLink = groupLink,
    bookings = bookings,
)

internal fun sampleBoardedBooking(name: String = "Mona Saeed") =
    GuideBoardedBookingDto("BRL-7K4M2X9P", name, 2, "2026-12-20", GuideAssignmentTripDto("burullus-dawn", "Burullus at dawn"))

internal fun sampleBoarding(
    result: String = GuideBoardingDto.BOARDED,
    booking: GuideBoardedBookingDto? = sampleBoardedBooking(),
    boardedAt: String? = "2026-12-20T04:58:00+02:00",
    reason: String? = null,
) = GuideBoardingDto(result, booking, boardedAt, reason)
