plugins {
    `kotlin-dsl`
}

// compileOnly: the root build script declares the same plugins (`apply false`), so they load once,
// into the root classloader, and every project applies the same class. Bundling them here as
// `implementation` would load a second copy.
dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.kover.gradlePlugin)
    compileOnly(libs.spotless.gradlePlugin)
    compileOnly(libs.detekt.gradlePlugin)

    // The build logic's own unit tests (MV-M10). kotlin("test") follows Gradle's embedded Kotlin, which this
    // included build compiles with; the JUnit 4 flavour is picked from `useJUnit()` below. The root's `check` (so
    // `./gradlew build`) depends on this `test` (seero.root); alone: `./gradlew -p build-logic test`.
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnit()
}

gradlePlugin {
    plugins {
        register("kmpLibrary") {
            id = "seero.kmp.library"
            implementationClass = "eg.seero.buildlogic.KmpLibraryConventionPlugin"
        }
        register("kmpCompose") {
            id = "seero.kmp.compose"
            implementationClass = "eg.seero.buildlogic.KmpComposeConventionPlugin"
        }
        register("kmpScreenshots") {
            id = "seero.kmp.screenshots"
            implementationClass = "eg.seero.buildlogic.ScreenshotTestsConventionPlugin"
        }
        register("kmpFeature") {
            id = "seero.kmp.feature"
            implementationClass = "eg.seero.buildlogic.KmpFeatureConventionPlugin"
        }
        register("kmpApp") {
            id = "seero.kmp.app"
            implementationClass = "eg.seero.buildlogic.KmpAppConventionPlugin"
        }
        register("androidApp") {
            id = "seero.android.app"
            implementationClass = "eg.seero.buildlogic.AndroidAppConventionPlugin"
        }
        register("architectureTests") {
            id = "seero.architecture-tests"
            implementationClass = "eg.seero.buildlogic.ArchitectureTestsConventionPlugin"
        }
        register("root") {
            id = "seero.root"
            implementationClass = "eg.seero.buildlogic.RootConventionPlugin"
        }
    }
}
