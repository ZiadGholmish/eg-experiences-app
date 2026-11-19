package eg.bahr.core.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import eg.bahr.core.database.room.BahrDatabase

actual abstract class DatabaseTest actual constructor()

internal actual fun inMemoryDatabase(): BahrDatabase =
    Room
        .inMemoryDatabaseBuilder<BahrDatabase>()
        .setDriver(BundledSQLiteDriver())
        .build()
