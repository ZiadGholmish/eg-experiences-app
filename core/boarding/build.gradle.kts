// Scanning tickets onto a departure (MG-M3, user 2026-12-11): the scan state machine host mode (M5-M5) and guide mode
// (MG-M2) share, one engine behind a per-mode seam (BoardingPort: each mode's board/undo routes and refusal reasons).
// No screens and no Compose: the camera and the result panel are core:designsystem's TicketScanner, and what a result
// reads as stays in each feature. seero-modularization graph: core:boarding → core:common, core:network (core:localization
// is approved too, unused so far). Must stay the one place scan logic lives before M5-M6 adds offline scanning.
plugins {
    id("seero.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // AppResult / AppError.
            implementation(projects.core.common)
            // ApiErrorCodes / ApiErrorReasons: a refused scan is told apart by its code and reason, never its message.
            implementation(projects.core.network)
            implementation(libs.kotlinx.coroutines.core)
            // MR-M1: `movedTo`, the Cairo date a revoked code's booking now stands on.
            implementation(libs.kotlinx.datetime)
        }
    }
}
