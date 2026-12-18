package eg.seero.core.database

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import eg.seero.core.database.room.SEERO_DATABASE_VERSION
import eg.seero.core.database.room.SeeroDatabase
import eg.seero.core.database.room.SeeroDatabaseConstructor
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
 * Version 1 is the first (MO-M1). Version 2 (MO-M2) adds `ticket_code` by an auto-migration: a v1 database with a booking
 * in it is migrated, validated against v2's exported schema, and opened by the app's build with its booking still there.
 * The next version adds its migration and a `runMigrationsAndValidate(3, …)` case here.
 *
 * iOS only: the native helper reads the schema directory by path. Android's helper reads it from instrumentation assets,
 * which the host tests (Robolectric, AGP's KMP library) do not package; the schema and the migrations are common code, so
 * one platform checks them for both.
 */
@OptIn(ExperimentalForeignApi::class)
class SeeroDatabaseMigrationTest {
    private val path = NSTemporaryDirectory() + "seero-migration-test.db"

    private val helper =
        MigrationTestHelper(
            schemaDirectoryPath = schemaDirectory(),
            fileName = path,
            driver = BundledSQLiteDriver(),
            databaseClass = SeeroDatabase::class,
            databaseFactory = { SeeroDatabaseConstructor.initialize() },
        )

    @AfterTest
    fun deleteFile() {
        NSFileManager.defaultManager.removeItemAtPath(path, null)
    }

    @Test
    fun `version 1 migrates to version 2 - the bookings stay and the codes table is there`() =
        runTest {
            val v1 = helper.createDatabase(1)
            try {
                v1.execSQL(
                    "INSERT INTO booking_detail (owner, ref, status, lastDay, tripSlug, json, etag, language, fetchedAtMillis) " +
                        "VALUES ('account', 'BRL-A', 'CONFIRMED', '2026-11-21', 'dawn', '{\"ref\":\"BRL-A\"}', NULL, 'ar', 1)",
                )
            } finally {
                v1.close()
            }
            // The auto-migration is the database's own (generated from the two exported schemas); none is passed here.
            helper.runMigrationsAndValidate(2, migrations = emptyList()).close()

            val database =
                Room
                    .databaseBuilder<SeeroDatabase>(name = path)
                    .setDriver(BundledSQLiteDriver())
                    .build()
            try {
                val store = RoomBookingStore(database)
                assertEquals("CONFIRMED", store.detail("BRL-A")?.booking?.status)
                assertNull(store.code("BRL-A"))
            } finally {
                database.close()
            }
        }

    @Test
    fun `the latest version as exported is what the code opens`() =
        runTest {
            helper.createDatabase(1).close()
            helper.runMigrationsAndValidate(SEERO_DATABASE_VERSION, migrations = emptyList()).close()

            val database =
                Room
                    .databaseBuilder<SeeroDatabase>(name = path)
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
        // The helper adds the database class's folder (eg.seero.core.database.room.SeeroDatabase/<version>.json) itself.
        assertNotNull(getenv(SCHEMA_DIR_VARIABLE)?.toKString(), "$SCHEMA_DIR_VARIABLE is not set")

    private companion object {
        const val SCHEMA_DIR_VARIABLE = "ROOM_SCHEMA_DIR"
    }
}
