plugins {
    id("seero.kmp.library")
    id("seero.kmp.compose")
    id("seero.kmp.screenshots")
}

compose.resources {
    publicResClass = true
    packageOfResClass = "eg.seero.core.localization.generated.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.components.resources)
            implementation(projects.core.common)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.compose.foundation)
        }
    }
}
