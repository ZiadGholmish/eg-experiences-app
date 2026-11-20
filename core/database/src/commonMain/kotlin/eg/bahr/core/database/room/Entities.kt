package eg.bahr.core.database.room

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/*
 * The tables (schema version 1, MO-M1). Every row has an [owner]: today always [OWNER_ACCOUNT], the signed-in account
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

/** One row ([id] [EPOCH_ROW]): bumped by every clear, so a write for a sign-in that has ended is refused. */
@Entity(tableName = "store_epoch")
internal data class StoreEpochEntity(
    @PrimaryKey val id: Int,
    val epoch: Long,
)

internal const val OWNER_ACCOUNT = "account"
internal const val EPOCH_ROW = 0
