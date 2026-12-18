package eg.seero.core.designsystem.components

import eg.seero.core.testing.SCREENSHOT_LOTTIE_LOADING_TAG
import org.junit.Test
import kotlin.test.assertEquals

/**
 * M6-M4: core:testing's screenshots wait while a SeeroLottie carries [SEERO_LOTTIE_LOADING_TAG], by a literal of its own
 * (it may not depend on the design system). If the two drift apart the wait silently stops, and every screenshot with
 * an animation goes back to being timing-dependent; this pins them together.
 */
class LottieLoadingTagTest {
    @Test
    fun `core testing waits on the tag the design system sets`() {
        assertEquals(SEERO_LOTTIE_LOADING_TAG, SCREENSHOT_LOTTIE_LOADING_TAG)
    }
}
