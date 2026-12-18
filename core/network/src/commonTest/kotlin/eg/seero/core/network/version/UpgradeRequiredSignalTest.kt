package eg.seero.core.network.version

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** A 426 stays until the server's config, answered after it, says the build may pass (a cached older answer does not). */
class UpgradeRequiredSignalTest {
    private val refusedAt = Instant.parse("2026-12-14T10:00:05Z")

    @Test
    fun `a config answer from before the refusal does not clear it - a later one does`() {
        val signal = UpgradeRequiredSignal()
        signal.raise("https://store", refusedAt)

        signal.clear(configTime = Instant.parse("2026-12-14T09:58:00Z"))
        assertEquals(UpgradeRequired("https://store", refusedAt), signal.required.value, "a cached answer from before")
        signal.clear(configTime = refusedAt)
        assertEquals(UpgradeRequired("https://store", refusedAt), signal.required.value, "the same second: not proven newer")

        signal.clear(configTime = Instant.parse("2026-12-14T10:01:00Z"))
        assertNull(signal.required.value)
    }

    @Test
    fun `without the times the answer is taken as it is`() {
        val signal = UpgradeRequiredSignal()
        signal.raise(null)
        signal.clear(configTime = Instant.parse("2026-12-14T09:58:00Z"))
        assertNull(signal.required.value)

        signal.raise(null, refusedAt)
        signal.clear(configTime = null)
        assertNull(signal.required.value)
    }

    @Test
    fun `a later refusal keeps the store link an earlier one named - and takes its own time`() {
        val signal = UpgradeRequiredSignal()
        signal.raise("https://store", refusedAt)
        val later = Instant.parse("2026-12-14T10:05:00Z")
        signal.raise(null, later)

        assertEquals(UpgradeRequired("https://store", later), signal.required.value)
    }
}
