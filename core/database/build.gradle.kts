// The traveller's bookings kept on the phone for offline use (MO-M1): a Room 3 database (AndroidX, Android + iOS). No
// project edges at all (seero-modularization: core:database → none): it stores the server's answers as it got them (raw
// JSON plus the few columns it sorts, prunes and clears by), and each feature decodes them with its own DTOs. The
// session it is cleared on, and the path it lives at, are handed in by the features and :composeApp.
plugins {
    id("seero.kmp.library")
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.androidx.room3.runtime)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            // Reads the few `Booking` fields the tables sort, prune and clear by from the server's JSON (BookingJson.kt).
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            // The phone's own SQLite: no native library added to the APK (the bundled driver would add one per ABI).
            implementation(libs.androidx.sqlite.framework)
        }
        iosMain.dependencies {
            // SQLite compiled into the framework: no `-lsqlite3` linker flag for Xcode to keep.
            implementation(libs.androidx.sqlite.bundled)
        }
        commonTest.dependencies {
            // MigrationTestHelper: opens each exported schema version and checks a migration lands on the next one.
            implementation(libs.androidx.room3.testing)
        }
        getByName("androidHostTest").dependencies {
            // The framework driver needs Android's SQLite: Robolectric's native one on the host JVM.
            implementation(libs.junit)
            implementation(libs.robolectric)
            implementation(libs.androidx.test.core)
        }
    }
}

// The exported schemas are committed (core/database/schemas/…/<version>.json): MigrationTestHelper reads them, and a
// change to an entity without a new version and migration shows up as a diff in review.
room3 {
    schemaDirectory("$projectDir/schemas")
}

// Room's processor per target (not kspCommonMainMetadata): each one generates the database's constructor for its platform.
dependencies {
    add("kspAndroid", libs.androidx.room3.compiler)
    add("kspIosArm64", libs.androidx.room3.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room3.compiler)
}

// SeeroDatabaseMigrationTest reads the exported schemas by path; simctl hands SIMCTL_CHILD_* to the test process unprefixed.
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_ROOM_SCHEMA_DIR", "$projectDir/schemas")
}
