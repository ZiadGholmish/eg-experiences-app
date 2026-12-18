package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * GAP-M1 (17 Dec device run): keeps a focused field above the keyboard and the sticky bar on top of it.
 *
 * Compose scrolls a field into view when it takes the focus, but not when the keyboard comes back for a field that
 * kept it (hidden with the system's down arrow, then the field tapped again). The screen's `imePadding` then lifts the
 * sticky bar over the field, which stays hidden under the bar. So the field asks to be brought into view each time
 * the keyboard's height changes while it is focused, after that frame's layout has shrunk the scrolling area.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.keepInViewWithKeyboard(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(requester, ime, density) {
        snapshotFlow { if (focused) ime.getBottom(density) else 0 }
            .distinctUntilChanged()
            .collectLatest { keyboard ->
                if (keyboard <= 0) return@collectLatest
                // The padding for this height is laid out on the next frame; measured before it, the area has not shrunk.
                withFrameNanos { }
                requester.bringIntoView()
            }
    }
    return bringIntoViewRequester(requester).onFocusChanged { focused = it.isFocused }
}
