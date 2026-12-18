plugins {
    id("seero.kmp.library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)

            api(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.client.auth)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kermit)
            implementation(libs.koin.core)
        }
        iosMain.dependencies {
            // PlatformHttp.ios.kt: the Darwin engine's session without the system HTTP cache (MO-M1 review #1). The same
            // engine :composeApp already ships; only its config type is named here.
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
    }
}

// NoUrlCacheTest's probe against a real server (MO-M1 review #1), only when asked:
// `./gradlew :core:network:iosSimulatorArm64Test -PcacheProbeUrl=http://127.0.0.1:8765/api/v1/me/bookings`.
// simctl hands SIMCTL_CHILD_* to the test process unprefixed.
providers.gradleProperty("cacheProbeUrl").orNull?.let { probe ->
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        environment("SIMCTL_CHILD_SEERO_CACHE_PROBE_URL", probe)
    }
}
