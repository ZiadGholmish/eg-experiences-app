package eg.bahr.feature.booking.data

import co.touchlab.kermit.Logger
import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.database.BookingStore
import eg.bahr.core.database.StoreEpoch
import eg.bahr.core.database.StoredDetail
import eg.bahr.core.database.storedBookingOf
import eg.bahr.core.database.tripSnapshotOf
import eg.bahr.core.datastore.StoredTicketCode
import eg.bahr.core.datastore.TicketCodeStore
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.Conditional
import eg.bahr.core.network.auth.AuthSession
import eg.bahr.core.network.auth.SessionState
import eg.bahr.core.network.decodeContract
import eg.bahr.core.network.decodeKept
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
import kotlinx.serialization.json.JsonObject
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

    /**
     * `getBooking`. Signed in and with no [phone] (a booking's details), the answer is kept on the phone (MO-M1) and the
     * next read sends its tag: a 304 answers the kept booking, its `serverNow` the server's clock from that answer.
     */
    suspend fun bookingByRef(
        ref: String,
        phone: String? = null,
    ): AppResult<BookingDto>

    /**
     * The booking [ref] as kept on the phone for the signed-in account (MO-M1): `getBooking`'s last answer, else the My
     * trips row (no cancellation, no day's plan); null when none is kept or nobody is signed in.
     */
    suspend fun keptBooking(ref: String): KeptBooking?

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

/**
 * A booking as kept on the phone (MO-M1), and when the server last said it was current ([updatedAt], the server's
 * clock), so the details never pass it off as live.
 */
internal data class KeptBooking(
    val booking: BookingDto,
    val updatedAt: Instant,
)

/**
 * A pass-through, except what is kept for offline use: the boarding codes (M5-M4) in [tickets], and a signed-in
 * account's bookings as `getBooking` answers them (MO-M1) in [store]. The store failing never fails the screen.
 */
internal class DefaultBookingRepository(
    private val api: BookingApiService,
    private val authSession: AuthSession,
    private val tickets: TicketCodeStore,
    private val store: BookingStore,
    private val clock: Clock = Clock.System,
) : BookingRepository {
    override suspend fun tripBySlug(slug: String): AppResult<BookingTripDto> = api.tripBySlug(slug)

    override suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>> = api.departuresFor(slug)

    override suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto> = api.placeHold(request)

    override suspend fun bookingByRef(
        ref: String,
        phone: String?,
    ): AppResult<BookingDto> {
        // A guest's read by phone, or nobody signed in: nothing of an account's to keep.
        if (phone != null || authSession.load() !is SessionState.SignedIn) return api.bookingByRef(ref, phone)
        // Read before the request: a sign-out while it is on its way makes the store refuse this answer (BookingStore).
        val epoch = safely { store.epoch() }
        val kept = epoch?.let { safely { store.detail(ref) } }
        return readKept(ref, epoch, kept)
    }

    private suspend fun readKept(
        ref: String,
        epoch: StoreEpoch?,
        kept: StoredDetail?,
    ): AppResult<BookingDto> {
        val answer =
            when (val result = api.bookingAnswer(ref, kept?.etag)) {
                is AppResult.Failure -> {
                    // Not this account's (any more), or not there: it must not show offline either.
                    if ((result.error as? AppError.Api)?.code == ApiErrorCodes.NOT_FOUND) safely { store.forget(ref) }
                    return result
                }
                is AppResult.Success -> result.data
            }
        return when (answer) {
            is Conditional.NotModified -> {
                val booking = kept?.let { decodeKept<BookingDto>(it.booking.json) }
                val serverTime = answer.serverTime
                // The kept booking is gone or unreadable, or the 304 has no clock to correct the stale serverNow with:
                // ask again for the whole answer.
                if (booking == null || serverTime == null) return readKept(ref, epoch, kept = null)
                epoch?.let { safely { store.confirmDetail(ref, serverTime, it) } }
                AppResult.Success(booking.copy(serverNow = serverTime.toString()))
            }
            is Conditional.Fresh -> {
                val booking =
                    when (val read = decodeContract<BookingDto>(answer.data)) {
                        is AppResult.Failure -> return read
                        is AppResult.Success -> read.data
                    }
                epoch?.let { keep(answer.data, answer.etag, answer.serverTime ?: booking.serverInstant(), answer.language, it) }
                AppResult.Success(booking)
            }
        }
    }

    /**
     * Keeps [json] (an openapi `Booking`) as its booking's details, unless a sign-out has happened since [epoch]. [tag] is
     * the language it was asked in.
     */
    private suspend fun keep(
        json: JsonObject,
        etag: String?,
        fetchedAt: Instant,
        tag: String?,
        epoch: StoreEpoch,
    ) {
        val row = storedBookingOf(json) ?: return
        safely { store.saveDetail(StoredDetail(row, etag, fetchedAt, tag), tripSnapshotOf(json, tag), epoch) }
    }

    override suspend fun keptBooking(ref: String): KeptBooking? {
        // Kept bookings are the signed-in account's; nobody signed in, none are shown (the store is cleared then too).
        if (authSession.load() !is SessionState.SignedIn) return null
        val kept = safely { store.detail(ref) } ?: safely { store.summary(ref) } ?: return null
        val booking = decodeKept<BookingDto>(kept.booking.json) ?: return null
        return KeptBooking(booking, kept.fetchedAt)
    }

    private fun BookingDto.serverInstant(): Instant = runCatchingParse { Instant.parse(serverNow) } ?: clock.now()

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "The bookings kept on the phone could not be read or written" }
            null
        }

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
        val epoch = safely { store.epoch() }
        val answer =
            when (val result = api.cancel(ref, idempotencyKey)) {
                is AppResult.Failure -> return result
                // A POST has no 304; anything but a body would break the contract.
                is AppResult.Success -> result.data as? Conditional.Fresh ?: return AppResult.Failure(AppError.Serialization("no body"))
            }
        val booking =
            when (val read = decodeContract<BookingDto>(answer.data)) {
                is AppResult.Failure -> return read
                is AppResult.Success -> read.data
            }
        forgetTicket(ref)
        // The cancelled booking replaces the kept one at once, in its details and its My trips rows (saveDetail), so offline
        // neither shows it as still booked. It carries no tag: the next read asks for it whole.
        if (epoch != null && authSession.load() is SessionState.SignedIn) {
            keep(answer.data, etag = null, fetchedAt = answer.serverTime ?: booking.serverInstant(), tag = answer.language, epoch = epoch)
        }
        return AppResult.Success(booking)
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
