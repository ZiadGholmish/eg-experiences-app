package eg.bahr.feature.booking.data

import co.touchlab.kermit.Logger
import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.datastore.StoredTicketCode
import eg.bahr.core.datastore.TicketCodeStore
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.auth.AuthSession
import eg.bahr.core.network.auth.SessionState
import eg.bahr.feature.booking.model.AccountContactDto
import eg.bahr.feature.booking.model.BookingCancellationQuoteDto
import eg.bahr.feature.booking.model.BookingDepartureDto
import eg.bahr.feature.booking.model.BookingDto
import eg.bahr.feature.booking.model.BookingTripDto
import eg.bahr.feature.booking.model.HeldSeatsDto
import eg.bahr.feature.booking.model.PaymentStartedDto
import eg.bahr.feature.booking.model.PlaceHoldRequest
import eg.bahr.feature.booking.model.StartPaymentRequest
import eg.bahr.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The booking data the view models read. An interface so view-model tests can hand in a fake
 * (the project uses hand-written fakes, no mocking library).
 */
internal interface BookingRepository {
    suspend fun tripBySlug(slug: String): AppResult<BookingTripDto>

    suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>>

    suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto>

    suspend fun bookingByRef(
        ref: String,
        phone: String? = null,
    ): AppResult<BookingDto>

    suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto>

    suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit>

    suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto>

    /** `abandonPayment`: the payment under way is given up, so another method can pay; answers the booking, HELD. */
    suspend fun abandonPayment(ref: String): AppResult<BookingDto>

    /**
     * The booking's boarding QR from the server (`getBookingTicket`, M5-M4). An answer is kept on the device for the bus
     * with no signal; the server saying there is none (409, 404) forgets the kept one, as the contract asks.
     */
    suspend fun ticket(ref: String): AppResult<TicketCodeDto>

    /**
     * The code kept from an earlier [ticket] for [ref], while its day has not ended and someone is signed in (the
     * screen reads bookings by the account's token alone); null otherwise.
     */
    suspend fun savedTicket(ref: String): TicketCodeDto?

    /** Forgets the code kept for [ref]: the booking read says it is no longer a ticket for a bus ahead. */
    suspend fun forgetTicket(ref: String)

    /** `getBookingCancellationQuote` (M6-B10): whether [ref] can be cancelled now, and what it would give back. */
    suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto>

    /**
     * `cancelBooking` (M6-B10) with [idempotencyKey], the same on a retry of one cancel. A success forgets the boarding
     * code kept for [ref]: the server stops it working at once.
     */
    suspend fun cancel(
        ref: String,
        idempotencyKey: String,
    ): AppResult<BookingDto>

    /** Whether someone is signed in (M3-M1: paying needs a customer's token); the checkout fills the payer's name from it. */
    val session: StateFlow<SessionState>

    /** [session] once the secure store has been read, so a tap right after launch does not see "unknown" as signed out. */
    suspend fun currentSession(): SessionState

    /**
     * The signed-in account's name and phone (`getMe`, MP-M5), which "Your details" starts with; null when nobody is
     * signed in or the read failed (the form then simply starts empty, as a guest's does).
     */
    suspend fun accountContact(): AccountContactDto?
}

/** A pass-through, except the boarding codes (M5-M4), which are kept for offline use in [tickets]. */
internal class DefaultBookingRepository(
    private val api: BookingApiService,
    private val authSession: AuthSession,
    private val tickets: TicketCodeStore,
    private val clock: Clock = Clock.System,
) : BookingRepository {
    override suspend fun tripBySlug(slug: String): AppResult<BookingTripDto> = api.tripBySlug(slug)

    override suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>> = api.departuresFor(slug)

    override suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto> = api.placeHold(request)

    override suspend fun bookingByRef(
        ref: String,
        phone: String?,
    ): AppResult<BookingDto> = api.bookingByRef(ref, phone)

    override suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto> = api.heldBooking(ref, phone)

    override suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit> = api.releaseHold(ref, phone)

    override suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto> = api.startPayment(ref, request)

    override suspend fun abandonPayment(ref: String): AppResult<BookingDto> = api.abandonPayment(ref)

    override suspend fun ticket(ref: String): AppResult<TicketCodeDto> {
        val result = api.ticket(ref)
        when (result) {
            is AppResult.Success -> keep { tickets.save(result.data.stored(), clock.now()) }
            is AppResult.Failure ->
                // The answer is about this booking: it has no code (any more), so a kept one must not board anyone.
                if ((result.error as? AppError.Api)?.code in NO_TICKET_CODES) keep { tickets.remove(ref) }
        }
        return result
    }

    override suspend fun savedTicket(ref: String): TicketCodeDto? {
        if (authSession.load() !is SessionState.SignedIn) {
            // Signed out since the codes were kept: they are the last account's, so none is shown and none stays.
            keep { tickets.clear() }
            return null
        }
        val stored = read { tickets.code(ref) } ?: return null
        val until = runCatchingParse { Instant.parse(stored.validUntil) } ?: return null
        return if (until > clock.now()) stored.dto() else null
    }

    override suspend fun forgetTicket(ref: String) = keep { tickets.remove(ref) }

    override suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto> = api.cancellationQuote(ref)

    override suspend fun cancel(
        ref: String,
        idempotencyKey: String,
    ): AppResult<BookingDto> {
        val result = api.cancel(ref, idempotencyKey)
        if (result is AppResult.Success) forgetTicket(ref)
        return result
    }

    /** The device's store failing is no reason to fail the screen: the code then just is not kept (or not forgotten). */
    private suspend fun keep(write: suspend () -> Unit) {
        try {
            write()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not update the kept boarding codes" }
        }
    }

    private suspend fun read(block: suspend () -> StoredTicketCode?): StoredTicketCode? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not read the kept boarding codes" }
            null
        }

    private inline fun <T> runCatchingParse(parse: () -> T): T? =
        try {
            parse()
        } catch (_: IllegalArgumentException) {
            null
        }

    override val session: StateFlow<SessionState> = authSession.state

    override suspend fun currentSession(): SessionState = authSession.load()

    override suspend fun accountContact(): AccountContactDto? {
        if (authSession.load() !is SessionState.SignedIn) return null
        return (api.me() as? AppResult.Success)?.data
    }
}

private fun TicketCodeDto.stored() = StoredTicketCode(ref = ref, qrPayload = qrPayload, validFrom = validFrom, validUntil = validUntil)

private fun StoredTicketCode.dto() = TicketCodeDto(qrPayload = qrPayload, ref = ref, validFrom = validFrom, validUntil = validUntil)

/**
 * `getBookingTicket`'s answers that mean "this booking has no code": 409 `TICKET_NOT_AVAILABLE`, or 404. The repository
 * forgets a kept code on them; the ticket says there is none.
 */
internal val NO_TICKET_CODES = setOf(ApiErrorCodes.CONFLICT, ApiErrorCodes.NOT_FOUND)

private const val LOG_TAG = "BookingRepository"
