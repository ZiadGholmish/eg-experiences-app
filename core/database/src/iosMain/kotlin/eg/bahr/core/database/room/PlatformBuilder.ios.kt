package eg.bahr.core.database.room

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

internal actual fun platformBuilder(path: String): RoomDatabase.Builder<BahrDatabase> =
    Room.databaseBuilder<BahrDatabase>(name = path).setDriver(BundledSQLiteDriver())
