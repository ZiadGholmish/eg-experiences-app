// Host mode (M5-M1): a host's own password sign-in (forced change included), their dates, the manifest of one date,
// the broadcast and manual bookings, all through `/api/v1/host/` with host mode's own session and client
// (core:network's HostSession / HostHttpClient). Named host-workspace like the web's: feature:host is the public host page.
plugins {
    id("seero.kmp.feature")
    id("seero.kmp.screenshots")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // The ticket scanner's state machine, shared with guide mode (MG-M3): an allowed feature → core:* edge.
            implementation(projects.core.boarding)
            // HG-M1: a guide's photo (the contract's `Image`, ImageDto) on the round avatar over the initial (InitialAvatar), as
            // feature:guide shows it. An allowed edge (feature → core:*).
            implementation(projects.core.catalog)
            implementation(libs.kermit)
            // The host's payouts on the Earnings tab, paged (M6-M2), as the other paged lists.
            implementation(libs.androidx.paging.common)
            implementation(libs.androidx.paging.compose)
        }
        // The ApiService tests run the real host client (core:network's hostApiHttpClient) on a MockEngine.
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            // asSnapshot for the Earnings view model's PagingData.
            implementation(libs.androidx.paging.testing)
        }
    }
}
