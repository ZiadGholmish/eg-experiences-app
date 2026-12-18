plugins {
    id("seero.kmp.feature")
    id("seero.kmp.screenshots")
}

kotlin {
    sourceSets {
        // The held-seats screen asks before Back gives the seats up. NavigationBackHandler (Android
        // system back, iOS back gesture) is only a runtime dependency of navigation-compose; Compose's
        // own BackHandler is deprecated in its favour.
        commonMain.dependencies {
            implementation(libs.navigationevent.compose)
            // The live hold is stored so it survives a restart and Home can offer to continue it
            // (M2-M4). An allowed edge: a feature may depend on any core module.
            implementation(projects.core.datastore)
            // A booking's details kept on the phone (MO-M1): shown at once, read again, written back; cleared on sign-out.
            implementation(projects.core.database)
            // Logs a failed local save of the hold (M2-M4 review #6); the hold itself still goes on.
            implementation(libs.kermit)
            // The ticket's boarding QR (M5-M4): qrose's pure-Kotlin encoder; the modules are drawn in Compose here.
            implementation(libs.qrose.encoder.matrix)
        }
        // The hosted checkout in a Custom Tab (M3-M1); iOS uses AuthenticationServices from the platform.
        androidMain.dependencies {
            implementation(libs.androidx.browser)
        }
        // BookingApiServiceTest runs the real client (core:network's apiHttpClient) on a MockEngine.
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
        }
        // Reads the drawn boarding QR back (M5-M4): what a host's camera would decode, checked on every build.
        getByName("androidHostTest").dependencies {
            implementation(libs.zxing.core)
        }
    }
}
