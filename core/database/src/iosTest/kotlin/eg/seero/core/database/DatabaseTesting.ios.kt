package eg.seero.core.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import eg.seero.core.database.room.SeeroDatabase

actual abstract class DatabaseTest actual constructor()

internal actual fun inMemoryDatabase(): SeeroDatabase =
    Room
        .inMemoryDatabaseBuilder<SeeroDatabase>()
        .setDriver(BundledSQLiteDriver())
        .build()
