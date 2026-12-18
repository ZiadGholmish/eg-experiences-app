package eg.seero.testing

import androidx.compose.ui.Modifier

/** Compose on iOS already reports a test tag as the accessibility identifier. */
internal actual fun Modifier.testTagsAsResourceIds(): Modifier = this
