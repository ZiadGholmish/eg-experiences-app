package eg.bahr.core.database.di

import eg.bahr.core.database.BookingStore
import eg.bahr.core.database.DEFAULT_PAST_RETENTION_DAYS
import eg.bahr.core.database.RoomBookingStore
import eg.bahr.core.database.room.openBahrDatabase
import org.koin.core.module.Module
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
        single<BookingStore> { RoomBookingStore(openBahrDatabase(databasePath()), pastRetentionDays) }
    }

/** The database's file name, in the app's private files on both platforms (:composeApp builds the path). */
const val BAHR_DATABASE_FILE = "bahr.db"
