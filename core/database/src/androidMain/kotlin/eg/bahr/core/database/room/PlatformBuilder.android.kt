package eg.bahr.core.database.room

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

internal actual fun platformBuilder(path: String): RoomDatabase.Builder<BahrDatabase> =
    Room.databaseBuilder<BahrDatabase>(name = path).setDriver(AndroidSQLiteDriver())
