// Work as a trip guide (MG-M1, PLAN MG): a signed-in account's guide profile, invite code and days off, opened from
// Profile. Guide mode itself (assignments, the scanner) joins in MG-M2. A feature like the others: core:* only.
plugins {
    id("bahr.kmp.feature")
    id("bahr.kmp.screenshots")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // The contract's `Image` (ImageDto) and the round avatar with the photo over the initial (InitialAvatar). An
            // allowed edge (feature → core:*), as feature:settings and feature:host have.
            implementation(projects.core.catalog)
        }
        commonTest.dependencies {
            // The ApiService and Koin graph tests run the real client (core:network's apiHttpClient) on a MockEngine.
            implementation(libs.ktor.client.mock)
        }
    }
}
