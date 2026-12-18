package eg.seero.push

import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.feature.booking.di.HoldReminder

/**
 * A tap on one of our pushes (M3-M5), from Android's notification intent or iOS's notification delegate, with the
 * push's string data (openapi `registerDevice`, "Push payload"): its `link` opens like any App Link / Universal Link,
 * in the Home tab; a `waitlist_seat_opened` push also says a place opened on the date, once the page has checked it is
 * still open; a hold reminder ([ref], M3-M7) opens that hold's seats; a booking's push (cancelled, changed, a host's
 * message: [BOOKING_PUSH_TYPES], M6-M1) opens that booking's details by [ref]; a guide's `guide_assignment` push
 * (MG-M2) opens guide mode's Assignments on [assignmentId]. A push without a `link` (a broadcast that points nowhere)
 * just opens the app.
 */
internal fun openPush(
    link: String?,
    type: String?,
    ref: String? = null,
    assignmentId: String? = null,
) {
    // A host asked the guide to work a date (MG-B2 `guide_assignment`, MG-M2): guide mode's Assignments, on that
    // request. The push has no link (the web has no such page).
    if (type == TYPE_GUIDE_ASSIGNMENT && !assignmentId.isNullOrBlank()) {
        AppDeepLinkInbox.offerAssignment(assignmentId)
        return
    }
    // The hold reminder (M3-M7; the phone's own, or a server `hold_expiring` push carrying the same keys): its held
    // seats, by reference, ahead of any link.
    if (type == HoldReminder.TYPE && !ref.isNullOrBlank()) {
        AppDeepLinkInbox.offerHold(ref)
        return
    }
    // Its `link` is the web ticket (`/b/{ref}`), which is no app link: the details read the booking by its reference.
    if (type in BOOKING_PUSH_TYPES && !ref.isNullOrBlank()) {
        AppDeepLinkInbox.offerBooking(ref)
        return
    }
    if (link.isNullOrBlank()) return
    AppDeepLinkInbox.offer(link, placeOpened = type == TYPE_SEAT_OPENED)
}

/** openapi `registerDevice`'s push `type` for "a host asked you to guide a date" (MG-B2), with `assignmentId`. */
internal const val TYPE_GUIDE_ASSIGNMENT = "guide_assignment"

/**
 * The push's `assignmentId` when its [type] is `guide_assignment`; null otherwise, so an id on any other push is never
 * passed on. Android keeps it on the tap's intent with this.
 */
internal fun assignmentToOpen(
    type: String?,
    assignmentId: String?,
): String? = assignmentId?.takeIf { type == TYPE_GUIDE_ASSIGNMENT }

/** openapi `registerDevice`'s push `type` for "a place opened". */
internal const val TYPE_SEAT_OPENED = "waitlist_seat_opened"

/**
 * openapi `registerDevice`'s push types that carry a booking's `ref` and say "open `getBooking`": a booking cancelled
 * (by staff or with its date) and a booking changed (M6-B3), a host's message to the date's travellers (M5-B2), and since
 * MR-M1 a booking moved to another date (MR-B1; the details read it and its new code, replacing the one kept).
 */
internal val BOOKING_PUSH_TYPES = setOf("booking_cancelled", "booking_changed", "host_message", "booking_date_changed")

/**
 * The push's `ref` when its [type] is one a tap opens by reference (a hold reminder, a booking's push); null otherwise,
 * so a reference on any other push is never passed on. Android keeps it on the tap's intent with this.
 */
internal fun refToOpen(
    type: String?,
    ref: String?,
): String? = ref?.takeIf { type == HoldReminder.TYPE || type in BOOKING_PUSH_TYPES }

/** The push data keys a tap reads (openapi `registerDevice`, "Push payload"). */
internal const val PUSH_LINK = "link"
internal const val PUSH_TYPE = "type"

/** A `guide_assignment` push's assignment id (MG-B2). */
internal const val PUSH_ASSIGNMENT_ID = "assignmentId"

/** A hold reminder's booking reference (M3-M7). */
internal const val PUSH_REF = HoldReminder.REF_KEY
