package eg.seero.testing

import androidx.compose.ui.Modifier

/**
 * Lets UI automation outside the process (the Maestro flows, ME-3) find a composable by its `testTag`. iOS already
 * reports a test tag as the element's accessibility identifier; Android reports it as a view resource id only when the
 * root asks for it, which it does in debug builds only. Semantics only: nothing drawn changes.
 */
internal expect fun Modifier.testTagsAsResourceIds(): Modifier
