package eg.seero.feature.settings.presentation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PlayCallTest {
    /** Stands in for Play's `InstallException`, an `ApiException`: checked, not a `RuntimeException`. */
    private class CheckedPlayFailure : Exception("Install Error(-9): The Play Store app is either not installed")

    @Test
    fun `a checked Play failure means no in-app update instead of a crash`() =
        runTest {
            assertNull(playCall<Boolean> { throw CheckedPlayFailure() })
        }

    @Test
    fun `a runtime Play failure means no in-app update`() =
        runTest {
            assertNull(playCall<Boolean> { throw IllegalStateException("no account") })
        }

    @Test
    fun `an answer from Play is passed through`() =
        runTest {
            assertEquals(true, playCall { true })
        }

    @Test
    fun `a cancelled call stays cancelled`() =
        runTest {
            assertFailsWith<CancellationException> { playCall<Boolean> { throw CancellationException("left") } }
        }
}
