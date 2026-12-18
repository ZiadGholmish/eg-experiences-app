package eg.seero.testing

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Set by `startApp` from the build's `isDebug` (ME-3 review #3): only debug builds report test tags as resource ids. A
 * release build keeps them to itself, since some carry data (a booking ref, a departure id) that accessibility services
 * would otherwise read as view ids.
 */
internal var exposeTestTags: Boolean = false

// Covers the tree under this node in the Activity's window; a dialog or sheet in a window of its own is matched by text.
@OptIn(ExperimentalComposeUiApi::class)
internal actual fun Modifier.testTagsAsResourceIds(): Modifier = if (exposeTestTags) semantics { testTagsAsResourceId = true } else this
