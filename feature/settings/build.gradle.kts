// Profile (M3-M0b; the Settings tab of M4-M8, user decision 2026-10-11): the account, Edit personal info,
// the language switch, the app version and the about line. Since MU-M1 also the app update: the server's versions
// (`getAppConfig`), the forced update screen and the offered update's banner, which :composeApp lays over every tab.
// The Profile tab's root; a feature like the others, so it depends on core:* only.
plugins {
    id("seero.kmp.feature")
    id("seero.kmp.screenshots")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // The stored language it reads and writes (AppSettingsStore). An allowed edge: a feature may
            // depend on any core module.
            implementation(projects.core.datastore)
            // MP-M2: a traveller's public profile draws the shared trip card, review card and page parts. An allowed
            // edge (feature → core:*), as feature:host and feature:reviews have.
            implementation(projects.core.catalog)
        }
        // The app update (MU-M1): Google Play In-App Updates on Android (no multiplatform artifact; iOS opens the App
        // Store page), and the activity-result launcher its update flow is started with.
        androidMain.dependencies {
            implementation(libs.play.app.update.ktx)
            implementation(libs.androidx.activity.compose)
        }
        // ProfileApiServiceTest and the Koin graph test run the real client on a MockEngine.
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
        }
    }
}
