package eg.seero.core.database.room

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/*
 * The tables (schema version 1, MO-M1; `ticket_code` since version 2, MO-M2). Every row has an [owner]: today always [OWNER_ACCOUNT], the signed-in account
 * (the store is cleared whenever nobody is; see BookingStore). The column is there so a later slot (a guest's bookings by
 * install, an account id) needs no table change. Instants are epoch milliseconds; days are ISO `yyyy-MM-dd`, which sort
 * as text.
 */

/** One booking of a My trips list, in the server's order ([position]); [json] is the openapi `Booking` item. */
@Entity(
    tableName = "booking_summary",
    primaryKeys = ["owner", "list", "ref"],
    indices = [Index(value = ["owner", "ref"]), Index(value = ["lastDay"])],
)
internal data class BookingSummaryEntity(
    val owner: String,
    val list: String,
    val ref: String,
    val position: Int,
    val status: String,
    val lastDay: String,
    val tripSlug: String?,
    val json: String,
)

/** A list's answer as a whole: the first page's `ETag`, when the server last confirmed it, its total and page count. */
@Entity(tableName = "booking_list", primaryKeys = ["owner", "list"])
internal data class BookingListEntity(
    val owner: String,
    val list: String,
    val etag: String?,
    val language: String?,
    val fetchedAtMillis: Long,
    val totalItems: Long,
    val pages: Int,
)

/** `getBooking`'s answer for one booking ([json]), with its `ETag` and when the server last confirmed it. */
@Entity(
    tableName = "booking_detail",
    primaryKeys = ["owner", "ref"],
    indices = [Index(value = ["lastDay"])],
)
internal data class BookingDetailEntity(
    val owner: String,
    val ref: String,
    val status: String,
    val lastDay: String,
    val tripSlug: String?,
    val json: String,
    val etag: String?,
    val language: String?,
    val fetchedAtMillis: Long,
)

/** A booked trip's title, cover (openapi `Image` JSON) and day's plan (`ItineraryStop[]` JSON), in [language]. */
@Entity(tableName = "trip_snapshot", primaryKeys = ["owner", "slug"])
internal data class TripSnapshotEntity(
    val owner: String,
    val slug: String,
    val title: String?,
    val coverJson: String?,
    val itineraryJson: String?,
    val language: String?,
)

/**
 * A booking's boarding QR code as `getBookingTicket` last answered it (MO-M2, version 2), fetched ahead so it opens at the
 * bus with no signal. [validFrom] / [validUntil] as the server sent them (Cairo offset); [validUntilMillis] the same
 * instant for pruning in SQL; [day] the Cairo day of [validFrom] (`yyyy-MM-dd`), which a booking moved to another date no
 * longer matches. [checkedAtMillis] is when the server last answered for it (its clock), [skewMillis] the server's clock
 * minus the phone's at that answer: what the window is judged by offline, so a wrong phone clock does not open it early.
 */
@Entity(tableName = "ticket_code", primaryKeys = ["owner", "ref"])
internal data class TicketCodeEntity(
    val owner: String,
    val ref: String,
    val qrPayload: String,
    val validFrom: String,
    val validUntil: String,
    val validUntilMillis: Long,
    val day: String,
    val etag: String?,
    val checkedAtMillis: Long,
    val skewMillis: Long,
)

/** One row ([id] [EPOCH_ROW]): bumped by every clear, so a write for a sign-in that has ended is refused. */
@Entity(tableName = "store_epoch")
internal data class StoreEpochEntity(
    @PrimaryKey val id: Int,
    val epoch: Long,
)

internal const val OWNER_ACCOUNT = "account"
internal const val EPOCH_ROW = 0
