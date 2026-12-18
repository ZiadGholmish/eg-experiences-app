package eg.seero.buildlogic

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType

/**
 * detekt (M3-M17) on every module, with the Compose rules (mrmans0n `compose-rules`) and the one shared
 * `config/detekt/detekt.yml` (on top of detekt's defaults, like seero-be's).
 *
 * The plain `detekt` task only, the one `check` runs: it reads the sources without compiling them, so it is fast
 * enough for the pre-commit hook and the same on every source set. detekt 1.23 points it at `src/main/kotlin` and
 * `src/test/kotlin` by default, which a Kotlin Multiplatform module does not have, so it would pass having read
 * nothing: here it reads the whole `src/` tree (commonMain, androidMain, iosMain and every test source set).
 * The type-resolving `detekt<SourceSet>` tasks the plugin also registers are not used.
 *
 * A module's `detekt-baseline.xml` is read when it exists (README → Static checks: each entry has a reason there).
 */
internal fun Project.configureDetekt() {
    pluginManager.apply("io.gitlab.arturbosch.detekt")
    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        source.setFrom(fileTree("src") { include("*/kotlin/**/*.kt") })
        baseline = file("detekt-baseline.xml")
        parallel = true
    }
    dependencies.add("detektPlugins", libs.library("compose-rules-detekt"))
    tasks.withType<Detekt>().configureEach {
        reports {
            xml.required.set(true)
            html.required.set(true)
            txt.required.set(false)
            sarif.required.set(false)
            md.required.set(false)
        }
    }
    tasks.matching { it.name == "check" }.configureEach { dependsOn("detekt") }
}
