package eg.seero.core.database.room

import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Opens the database at [path] (absolute; :composeApp knows each platform's private files directory). A downgrade (an
 * older build installed over a newer one) drops the tables rather than refusing to open: everything here is a copy of
 * what the server has, read again on the next refresh. An upgrade always goes through a tested migration.
 */
internal fun openSeeroDatabase(path: String): SeeroDatabase =
    platformBuilder(path)
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()

/**
 * A builder for the file at [path] on the platform's driver (Android: the phone's own SQLite; iOS: SQLite bundled into
 * the framework). Per platform: Room's context-free `databaseBuilder` is declared on each target, not in common code.
 */
internal expect fun platformBuilder(path: String): RoomDatabase.Builder<SeeroDatabase>
