plugins {
    id("seero.kmp.library")
    id("seero.kmp.compose")
    id("seero.kmp.screenshots")
}

compose.resources {
    // Internal: features reach fonts and icons only through SeeroTheme and SeeroIcons.
    publicResClass = false
    packageOfResClass = "eg.seero.core.designsystem.generated.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            // Allowed edge (seero-modularization graph): component copy comes from string resources.
            implementation(projects.core.localization)
            // SeeroFormat takes LocalDate / LocalTime (tokens: 24h, Western digits).
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.core)
            // RefreshesOnReturn (M3-M0b): a screen's resume, shared by My trips and Profile. A library, not a module edge.
            implementation(libs.androidx.lifecycle.runtimeCompose)
            // SeeroLottie (M3-M8): the Lottie player, and the JSON tree the animations are re-tinted through
            // per theme. Libraries, not module edges.
            implementation(libs.compottie)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            // PhotoPicker (M3-M4, here since MG-M1): the system Photo Picker (rememberLauncherForActivityResult +
            // PickVisualMedia), and the picked photo's EXIF orientation through AndroidX's reader rather than the
            // platform's (M3-M17, Android Lint). Libraries, not module edges.
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.exifinterface)
            // ShareSheet (M3-M15, here since MG-M1) logs a missing chooser the way the rest of the app logs. A library.
            implementation(libs.kermit)
            // TicketCamera (M5-M5, here since MG-M2: host mode and guide mode both scan tickets): CameraX with ML Kit's
            // bundled QR reader. iOS uses AVFoundation from the platform libraries. Libraries, not module edges.
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.androidx.camera.mlkitVision)
            implementation(libs.mlkit.barcodeScanning)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            // Test-only edge: the screenshot tests drive ProvideAppLanguage with AppLanguage.
            implementation(projects.core.common)
        }
    }
}
