package eg.bahr.core.database

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import eg.bahr.core.database.room.BAHR_DATABASE_VERSION
import eg.bahr.core.database.room.BahrDatabase
import eg.bahr.core.database.room.BahrDatabaseConstructor
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.posix.getenv
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The exported schemas (core/database/schemas/, committed) against the code (MO-M1). Room's MigrationTestHelper builds
 * a database from each exported version and checks a migration lands exactly on the next one's schema; the app's own
 * Room build then opens it, so an entity changed without a new version fails here, not on a phone.
 *
 * Version 1 is the first: there is nothing to migrate yet. This checks that v1's exported schema is the one the code
 * opens; the next version adds `MIGRATION_1_2` to `openBahrDatabase` and a `runMigrationsAndValidate(2, …)` case here.
 *
 * iOS only: the native helper reads the schema directory by path. Android's helper reads it from instrumentation assets,
 * which the host tests (Robolectric, AGP's KMP library) do not package; the schema and the migrations are common code, so
 * one platform checks them for both.
 */
@OptIn(ExperimentalForeignApi::class)
class BahrDatabaseMigrationTest {
    private val path = NSTemporaryDirectory() + "bahr-migration-test.db"

    private val helper =
        MigrationTestHelper(
            schemaDirectoryPath = schemaDirectory(),
            fileName = path,
            driver = BundledSQLiteDriver(),
            databaseClass = BahrDatabase::class,
            databaseFactory = { BahrDatabaseConstructor.initialize() },
        )

    @AfterTest
    fun deleteFile() {
        NSFileManager.defaultManager.removeItemAtPath(path, null)
    }

    @Test
    fun `version 1 as exported is what the code opens`() =
        runTest {
            helper.createDatabase(1).close()
            helper.runMigrationsAndValidate(BAHR_DATABASE_VERSION, migrations = emptyList()).close()

            val database =
                Room
                    .databaseBuilder<BahrDatabase>(name = path)
                    .setDriver(BundledSQLiteDriver())
                    .build()
            try {
                val store = RoomBookingStore(database)
                assertNull(store.list("upcoming"))
                assertEquals(0L, store.epoch().value)
            } finally {
                database.close()
            }
        }

    private fun schemaDirectory(): String =
        // Passed in by the build (core/database/build.gradle.kts, as SIMCTL_CHILD_ROOM_SCHEMA_DIR for the simulator).
        // The helper adds the database class's folder (eg.bahr.core.database.room.BahrDatabase/<version>.json) itself.
        assertNotNull(getenv(SCHEMA_DIR_VARIABLE)?.toKString(), "$SCHEMA_DIR_VARIABLE is not set")

    private companion object {
        const val SCHEMA_DIR_VARIABLE = "ROOM_SCHEMA_DIR"
    }
}
