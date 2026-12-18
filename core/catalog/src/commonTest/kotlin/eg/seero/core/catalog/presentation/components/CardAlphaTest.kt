package eg.seero.core.catalog.presentation.components

import eg.seero.core.designsystem.theme.SeeroAlpha
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A filter switch's cards never blink out (the white flash on a chip tap): from the stale dim they
 * fade up to full, and no frame of the landing draws them below the dim.
 */
class CardAlphaTest {
    @Test
    fun `the landing frame keeps the stale dim rather than dropping the cards to nothing`() {
        assertEquals(SeeroAlpha.stale, cardAlpha(dim = SeeroAlpha.stale, progress = 0f))
    }

    @Test
    fun `no frame of the landing goes below the stale dim`() {
        for (step in 0..STEPS) {
            val t = step / STEPS.toFloat()
            // The dim rises over a shorter span than the settle, as rememberListMotion runs them.
            val dim = minOf(1f, SeeroAlpha.stale + (1f - SeeroAlpha.stale) * t * DIM_SPEEDUP)
            val alpha = cardAlpha(dim = dim, progress = t)
            assertTrue(alpha >= SeeroAlpha.stale, "alpha $alpha at $t dips below the stale dim")
        }
    }

    @Test
    fun `settled cards follow the refresh dim alone`() {
        assertEquals(1f, cardAlpha(dim = 1f, progress = 1f))
        assertEquals(SeeroAlpha.stale, cardAlpha(dim = SeeroAlpha.stale, progress = 1f))
    }

    private companion object {
        const val STEPS = 20

        /** The dim's span (`SeeroMotion.Short`) against the settle's (`SeeroMotion.Medium`), roughly. */
        const val DIM_SPEEDUP = 1.6f
    }
}
