package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.PickupDto

/*
 * "Change pickup" on a booking's details (MK-M1, `changeMyBookingPickup`). The booking names only its own pickup, so the
 * choices are its trip's (`getTrip`), with their times on the booking's date. `Booking` carries no cutoff: the change is
 * offered while that date reads open on the trip (sold out still counts, its cutoff has not passed), and the server's
 * PICKUP_CHANGE_CLOSED takes it away again.
 */

/** The confirm sheet: the pickup picked in it ([selectedId], the booking's own at first), and how the send went. */
internal data class PickupSheet(
    val choices: List<PickupChoice>,
    val selectedId: String?,
    val sending: Boolean = false,
    val problem: PickupProblem? = null,
) {
    /** Nothing to send while one is on its way, or when the booking's own pickup is the one picked. */
    fun canConfirm(current: String?): Boolean = !sending && selectedId != null && selectedId != current
}

/** Why the last change did not go through. */
internal sealed interface PickupProblem {
    /** PICKUP_CHANGE_CLOSED: past the date's cutoff, the date not open, or the booking no longer holds seats. */
    data object Closed : PickupProblem

    /** PICKUP_UNKNOWN: the pickup picked was taken off the trip meanwhile; the choices were read again. */
    data object Gone : PickupProblem

    /** Anything else (no answer included): nothing changed, and sending again is safe (the same pickup twice is a no-op). */
    data class Failed(
        val error: AppError,
    ) : PickupProblem
}

/** Statuses whose pickup may still change (openapi `changeMyBookingPickup`): the seats are still held. */
private val CHANGEABLE_STATUSES = setOf("HELD", "PAYMENT_PENDING", "CONFIRMED")

/** Whether [this] booking may ask for its trip's pickups at all: it has one, holds its seats, and its date stands. */
internal val BookingDto.mayChangePickup: Boolean
    get() = pickup != null && status in CHANGEABLE_STATUSES && dateCalledOff != true && !trip?.slug.isNullOrBlank()

/**
 * The pickups [booking] may move to on [trip], with their times on its departure; null when there is no change to offer:
 * one pickup only, its departure not found for sure, or not open on the trip any more (cancelled, closed, gone).
 */
internal fun BookingTripDto.pickupChoicesFor(booking: BookingDto): List<PickupChoice>? {
    val departure = departureOf(booking) ?: return null
    if (departure.availability != DateAvailability.Open && departure.availability != DateAvailability.SoldOut) return null
    return pickupChoices(departure).takeIf { it.size > 1 }
}

/**
 * [booking]'s own departure among the trip's dates: the one it names (`Booking.departureId`, MPC-B2), and only that one.
 * Not among the trip's dates → null, never another bus of that date (MK-M1 review #2: a morning and an evening bus).
 *
 * A booking without the id (an older server) is matched as MK-M1 did: on its date, the departure whose time at the
 * booking's pickup is the time the booking shows there. None or several alike → null, no change offered.
 */
private fun BookingTripDto.departureOf(booking: BookingDto): BookingDepartureDto? {
    booking.departureId?.let { id -> return dates.firstOrNull { it.id == id } }
    val sameDay = dates.filter { it.date == booking.date }
    val own = booking.pickup ?: return null
    // No time on the booking's pickup to tell them apart by: only a date with one departure is certain.
    val time = own.timeLocal ?: return sameDay.singleOrNull()
    return sameDay.singleOrNull { departure -> departure.timeAt(own) == time }
}

/** The bus's time at [pickup] on this departure: the server's, else its start plus the pickup's offset, as the server works it. */
private fun BookingDepartureDto.timeAt(pickup: PickupDto): String? =
    pickupTimes?.firstOrNull { it.pickupId == pickup.id }?.timeLocal ?: pickupClock(departTime, pickup.offsetMinutes)?.time
