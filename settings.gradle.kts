rootProject.name = "Seero"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    // Convention plugins (seero.kmp.library, seero.kmp.feature, seero.kmp.app, seero.android.app, …).
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

// The Android application (M3-M13): AGP 9 keeps `com.android.application` out of Kotlin Multiplatform modules,
// so the APK is built here around :composeApp (a KMP library; the iOS framework is still built there).
include(":androidApp")
include(":composeApp")

// Core modules — no core module may depend on a feature module.
include(":core:common")
include(":core:network")
include(":core:designsystem")
include(":core:localization")
include(":core:datastore")
// What Home, the trip lists and the map share (M4-M1c): no screens.
include(":core:catalog")
// The traveller's bookings kept for offline use (MO-M1): Room 3, no project edges.
include(":core:database")
// Scanning tickets onto a departure (MG-M3): the scan state machine host mode and guide mode share. No screens.
include(":core:boarding")

// Test-only: helpers for other modules' test source sets (seero-modularization: core:testing → core:common).
include(":core:testing")

// Feature modules — one per area of the `/api/v1/**` contract.
include(":feature:splash")
include(":feature:home")
// The trip area, split from feature:trips (M3-M16, user decision 2026-10-23): the trip page, the category and
// "See all" lists, search, a host's page and "See all reviews". What two of them share is core:catalog's.
include(":feature:trip-details")
include(":feature:trip-listing")
include(":feature:search")
include(":feature:host")
include(":feature:reviews")
include(":feature:booking")
include(":feature:map")
// The Settings tab (M4-M8, user decision 2026-10-11).
include(":feature:settings")
// Sign-in with Apple or Google, the account (M3-M0).
include(":feature:auth")
// The My trips tab (M3-M0).
include(":feature:mytrips")
include(":feature:notifications")
// Host mode (M5-M1): a host's own sign-in, dates, manifest, broadcast and manual bookings (PLAN §5b's feature:host-workspace).
include(":feature:host-workspace")
// Freelance trip guides (MG, PLAN MG): the guide profile from Profile (MG-M1); guide mode joins in MG-M2.
include(":feature:guide")

// JVM, test-only: ModuleGraphTest (Konsist) enforces the seero-modularization rules.
include(":architecture-tests")
