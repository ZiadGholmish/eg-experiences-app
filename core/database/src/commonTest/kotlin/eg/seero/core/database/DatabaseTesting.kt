package eg.seero.core.database

import eg.seero.core.database.room.SeeroDatabase

/**
 * The base of every test that opens a real database: on the Android host it runs under Robolectric (the framework
 * driver needs Android's SQLite), on iOS as it is (the bundled driver).
 */
expect abstract class DatabaseTest()

/** A fresh in-memory database on the platform's own driver, the one the app uses. */
internal expect fun inMemoryDatabase(): SeeroDatabase
