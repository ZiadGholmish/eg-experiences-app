package eg.bahr.core.database.room

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
internal interface BookingDao {
    // ---------- lists ----------

    @Query("SELECT * FROM booking_summary WHERE owner = :owner AND list = :list ORDER BY position")
    suspend fun summaries(
        owner: String,
        list: String,
    ): List<BookingSummaryEntity>

    @Query("SELECT * FROM booking_summary WHERE owner = :owner AND ref = :ref LIMIT 1")
    suspend fun summary(
        owner: String,
        ref: String,
    ): BookingSummaryEntity?

    @Query("SELECT MAX(position) FROM booking_summary WHERE owner = :owner AND list = :list")
    suspend fun lastPosition(
        owner: String,
        list: String,
    ): Int?

    /** A newer answer for [ref] (its details, a cancel) replaces its row in every list, in place. */
    @Query(
        "UPDATE booking_summary SET status = :status, lastDay = :lastDay, tripSlug = :tripSlug, json = :json " +
            "WHERE owner = :owner AND ref = :ref",
    )
    suspend fun updateSummaries(
        owner: String,
        ref: String,
        status: String,
        lastDay: String,
        tripSlug: String?,
        json: String,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummaries(rows: List<BookingSummaryEntity>)

    @Query("DELETE FROM booking_summary WHERE owner = :owner AND list = :list")
    suspend fun deleteSummaries(
        owner: String,
        list: String,
    )

    @Query("SELECT * FROM booking_list WHERE owner = :owner AND list = :list")
    suspend fun listState(
        owner: String,
        list: String,
    ): BookingListEntity?

    @Upsert
    suspend fun upsertListState(state: BookingListEntity)

    @Query("UPDATE booking_list SET fetchedAtMillis = :fetchedAtMillis WHERE owner = :owner AND list = :list")
    suspend fun touchList(
        owner: String,
        list: String,
        fetchedAtMillis: Long,
    ): Int

    // ---------- details ----------

    @Query("SELECT * FROM booking_detail WHERE owner = :owner AND ref = :ref")
    suspend fun detail(
        owner: String,
        ref: String,
    ): BookingDetailEntity?

    @Upsert
    suspend fun upsertDetail(detail: BookingDetailEntity)

    @Query("UPDATE booking_detail SET fetchedAtMillis = :fetchedAtMillis WHERE owner = :owner AND ref = :ref")
    suspend fun touchDetail(
        owner: String,
        ref: String,
        fetchedAtMillis: Long,
    ): Int

    @Query("DELETE FROM booking_detail WHERE owner = :owner AND ref = :ref")
    suspend fun deleteDetail(
        owner: String,
        ref: String,
    )

    @Query("DELETE FROM booking_summary WHERE owner = :owner AND ref = :ref")
    suspend fun deleteSummary(
        owner: String,
        ref: String,
    )

    // ---------- trips ----------

    @Query("SELECT * FROM trip_snapshot WHERE owner = :owner AND slug = :slug")
    suspend fun trip(
        owner: String,
        slug: String,
    ): TripSnapshotEntity?

    @Upsert
    suspend fun upsertTrip(trip: TripSnapshotEntity)

    // ---------- clearing, pruning ----------

    @Query("DELETE FROM booking_summary WHERE owner = :owner")
    suspend fun deleteAllSummaries(owner: String)

    @Query("DELETE FROM booking_list WHERE owner = :owner")
    suspend fun deleteAllListStates(owner: String)

    @Query("DELETE FROM booking_detail WHERE owner = :owner")
    suspend fun deleteAllDetails(owner: String)

    @Query("DELETE FROM trip_snapshot WHERE owner = :owner")
    suspend fun deleteAllTrips(owner: String)

    @Query("DELETE FROM booking_summary WHERE lastDay < :before")
    suspend fun pruneSummaries(before: String)

    @Query("DELETE FROM booking_detail WHERE lastDay < :before")
    suspend fun pruneDetails(before: String)

    @Query(
        """
        DELETE FROM trip_snapshot WHERE NOT EXISTS (
            SELECT 1 FROM booking_summary s WHERE s.owner = trip_snapshot.owner AND s.tripSlug = trip_snapshot.slug
        ) AND NOT EXISTS (
            SELECT 1 FROM booking_detail d WHERE d.owner = trip_snapshot.owner AND d.tripSlug = trip_snapshot.slug
        )
        """,
    )
    suspend fun pruneOrphanTrips()

    // ---------- epoch ----------

    @Query("SELECT epoch FROM store_epoch WHERE id = $EPOCH_ROW")
    suspend fun epoch(): Long?

    @Upsert
    suspend fun setEpoch(row: StoreEpochEntity)
}
