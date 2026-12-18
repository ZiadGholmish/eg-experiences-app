package eg.seero.core.database.di

import eg.seero.core.database.BookingStore
import eg.seero.core.database.DEFAULT_PAST_RETENTION_DAYS
import eg.seero.core.database.RoomBookingStore
import eg.seero.core.database.TicketCodeStore
import eg.seero.core.database.room.openSeeroDatabase
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The database at [databasePath] (absolute; the app module knows each platform's private files directory), opened on
 * first use. [pastRetentionDays]: how long a booking stays after its trip ended (PLAN MO-M1, default 30).
 */
fun databaseModule(
    databasePath: () -> String,
    pastRetentionDays: Int = DEFAULT_PAST_RETENTION_DAYS,
): Module =
    module {
        // One store over one database for the bookings and their boarding codes (MO-M2): two singles would open the file twice.
        single { RoomBookingStore(openSeeroDatabase(databasePath()), pastRetentionDays) } binds
            arrayOf(BookingStore::class, TicketCodeStore::class)
    }

/** The database's file name, in the app's private files on both platforms (:composeApp builds the path). */
const val SEERO_DATABASE_FILE = "seero.db"
