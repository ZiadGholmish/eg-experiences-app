// Host mode (M5-M1): a host's own password sign-in (forced change included), their dates, the manifest of one date,
// the broadcast and manual bookings, all through `/api/v1/host/` with host mode's own session and client
// (core:network's HostSession / HostHttpClient). Named host-workspace like the web's: feature:host is the public host page.
plugins {
    id("bahr.kmp.feature")
    id("bahr.kmp.screenshots")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kermit)
            // The host's payouts on the Earnings tab, paged (M6-M2), as the other paged lists.
            implementation(libs.androidx.paging.common)
            implementation(libs.androidx.paging.compose)
        }
        // The ticket scanner's camera on Android (M5-M5): CameraX with ML Kit's bundled QR reader, and the permission
        // prompt (activity-compose). iOS uses AVFoundation from the platform libraries, so it needs nothing here.
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.androidx.camera.mlkitVision)
            implementation(libs.mlkit.barcodeScanning)
        }
        // The ApiService tests run the real host client (core:network's hostApiHttpClient) on a MockEngine.
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            // asSnapshot for the Earnings view model's PagingData.
            implementation(libs.androidx.paging.testing)
        }
    }
}
