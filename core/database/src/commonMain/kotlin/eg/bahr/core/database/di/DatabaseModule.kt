package eg.bahr.core.database.di

import eg.bahr.core.database.BookingStore
import eg.bahr.core.database.DEFAULT_PAST_RETENTION_DAYS
import eg.bahr.core.database.RoomBookingStore
import eg.bahr.core.database.TicketCodeStore
import eg.bahr.core.database.room.openBahrDatabase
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
        single { RoomBookingStore(openBahrDatabase(databasePath()), pastRetentionDays) } binds
            arrayOf(BookingStore::class, TicketCodeStore::class)
    }

/** The database's file name, in the app's private files on both platforms (:composeApp builds the path). */
const val BAHR_DATABASE_FILE = "bahr.db"
