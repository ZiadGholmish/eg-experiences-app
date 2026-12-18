package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.navigation.HoldRoute
import kotlin.time.Duration
import kotlin.time.Instant

/*
 * Reading the device's stored hold back, shared by the hold screen, Home's "Continue your booking"
 * card and the second-hold guard on date + party, so all three decide "still held" the same way.
 */

/**
 * The deadline, if the server says the seats are still held for this booking: HELD or
 * PAYMENT_PENDING with a deadline that parses. Anything else means they are not.
 */
internal fun BookingDto.liveDeadline(receivedAt: Instant): HoldDeadline? =
    if (status in HoldViewModel.HELD_STATUSES) HoldDeadline.from(holdExpiresAt, serverNow, receivedAt) else null

/**
 * The held-seats screen for a stored hold the server has just called live ([booking], with the
 * deadline [holdExpiresAt] it sent, answered at [serverNow] on the server's clock). The countdown
 * takes this fresh pair, so it is right from the first frame even if the screen's own re-read fails;
 * the progress bar's 100 % is the hold's full length from the stored placement pair.
 *
 * [holdExpiresAt] is passed in, not read off [booking], because it is non-null only once
 * [liveDeadline] has accepted the answer, which callers do first.
 */
internal fun reopenedHold(
    stored: StoredHold,
    booking: BookingDto,
    holdExpiresAt: String,
    serverNow: String = booking.serverNow,
): HoldRoute =
    HoldRoute(
        ref = stored.ref,
        holdExpiresAt = holdExpiresAt,
        serverNow = serverNow,
        totalAmount = booking.total.amount,
        totalCurrency = booking.total.currencyCode,
        totalPiastres = booking.total.amountPiastres,
        guestPhone = stored.guestPhone,
        holdLengthSeconds = HoldDeadline.length(stored.holdExpiresAt, stored.serverNow)?.inWholeSeconds,
        paymentMethods = booking.paymentMethods,
        // MPC-M1: the hold's promo code as read, and its departure, which lets a new code be priced: the read's own
        // (`Booking.departureId`, MPC-B2), so a hold placed on any install can preview; else (an older server) the one stored
        // with the hold if this install placed it. With neither, a new code is not offered (it could not be shown priced).
        departureId = booking.departureId ?: stored.departureId,
        partySize = booking.partySize,
        listTotalAmount = booking.promo?.let { booking.listTotal?.amount },
        listTotalPiastres = booking.promo?.let { booking.listTotal?.amountPiastres },
        promoCode = booking.promo?.code,
        promoDiscountAmount = booking.promo?.discount?.amount,
        promoDiscountPiastres = booking.promo?.discount?.amountPiastres,
    )

/** NOT_FOUND: an unknown ref, or a phone that does not match (the server answers both the same way). */
internal fun AppError.isNotFound(): Boolean = this is AppError.Api && code == ApiErrorCodes.NOT_FOUND

/** How long to wait before re-reading after [emptyChecks] reads in a row came back empty or failed. */
internal fun recheckBackoff(emptyChecks: Int): Duration {
    val shift = (emptyChecks - 1).coerceIn(0, MAX_BACKOFF_SHIFT)
    return (HoldViewModel.FIRST_RECHECK * (1 shl shift)).coerceAtMost(HoldViewModel.MAX_RECHECK)
}

private const val MAX_BACKOFF_SHIFT = 4

/** Statuses of a paid booking: the hold is over because it was bought (COMPLETED once the trip is past, M6-B5b). */
internal val PAID_STATUSES = setOf("CONFIRMED", "COMPLETED")

internal const val PAYMENT_PENDING = "PAYMENT_PENDING"

/**
 * The reminder after a read that called [ref] live (M3-M1 decision): "pay before the seats are released" is wrong
 * once a payment is under way (PAYMENT_PENDING; the server's grace keeps the seats meanwhile), so it is cancelled
 * then. A declined payment reads HELD again, and the next read schedules it afresh.
 */
internal suspend fun HoldReminderSchedule.onLiveRead(
    ref: String,
    booking: BookingDto,
    deadline: HoldDeadline,
) {
    if (booking.status == PAYMENT_PENDING) onEnded(ref) else onHeld(ref, deadline, booking.trip?.title, booking.partySize)
}
