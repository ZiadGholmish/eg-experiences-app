package eg.bahr.core.database.room

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

/**
 * The app's one database (MO-M1). A new version needs a `Migration` registered in [openBahrDatabase] and a test in
 * `BahrDatabaseMigrationTest`: the exported schemas under `core/database/schemas/` are what that test opens.
 */
@Database(
    entities = [
        BookingSummaryEntity::class,
        BookingListEntity::class,
        BookingDetailEntity::class,
        TripSnapshotEntity::class,
        StoreEpochEntity::class,
    ],
    version = BAHR_DATABASE_VERSION,
    exportSchema = true,
)
@ConstructedBy(BahrDatabaseConstructor::class)
internal abstract class BahrDatabase : RoomDatabase() {
    abstract fun bookings(): BookingDao
}

/** Room generates each platform's `actual` (KSP per target). */
@Suppress("KotlinNoActualForExpect")
internal expect object BahrDatabaseConstructor : RoomDatabaseConstructor<BahrDatabase> {
    override fun initialize(): BahrDatabase
}

internal const val BAHR_DATABASE_VERSION = 1
