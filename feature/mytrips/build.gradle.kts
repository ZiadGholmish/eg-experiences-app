// My trips (M3-M0, user decisions 2026-10-12): the fifth tab, Upcoming · Waiting list · Past for the
// signed-in account (one list of sections since MV-M2), a sign-in prompt otherwise. A feature like the others: core:* only.
plugins {
    id("seero.kmp.feature")
    id("seero.kmp.screenshots")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // Past is a paged list (`GET /me/bookings?status=past`, MV-M2), on AndroidX Paging like the trip lists.
            implementation(libs.androidx.paging.common)
            implementation(libs.androidx.paging.compose)
            // Signed out: this device's waiting-list joins (WaitlistMemory) with the titles the card cache
            // knows, and the shared image and paging helpers. An allowed edge: a feature may use any core module.
            implementation(projects.core.catalog)
            // The bookings kept on the phone (MO-M1): shown at once, refreshed, written back.
            implementation(projects.core.database)
        }
        commonTest.dependencies {
            // MyTripsApiServiceTest runs the real client (core:network's apiHttpClient) on a MockEngine.
            implementation(libs.ktor.client.mock)
            implementation(libs.androidx.paging.testing)
            // MyTripsRepositoryTest builds the real repository: its WaitlistMemory reads core:datastore's joins store
            // (core:testing's fake). A test-only feature → core:* edge, allowed by the graph.
            implementation(projects.core.datastore)
        }
    }
}
