package eg.seero.core.database

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import eg.seero.core.database.room.SeeroDatabase
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric's native SQLite stands in for the phone's under the framework driver (src/androidHostTest/resources pins the SDK).
@RunWith(RobolectricTestRunner::class)
actual abstract class DatabaseTest actual constructor()

internal actual fun inMemoryDatabase(): SeeroDatabase =
    Room
        .inMemoryDatabaseBuilder<SeeroDatabase>()
        .setDriver(AndroidSQLiteDriver())
        .build()
