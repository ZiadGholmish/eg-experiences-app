package eg.seero.feature.settings.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.UpdateOfferStore
import eg.seero.core.network.version.UpgradeRequiredSignal
import eg.seero.core.testing.FixedClock
import eg.seero.feature.settings.model.AppConfigDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * MU-M1's update state: below `minVersion` or after a 426, blocked; below `latestVersion`, offered until answered; launch
 * and resume ask at most hourly, but every resume while blocked; a lowered minimum lets the app through; a failed read
 * changes nothing. The server's answers come from a hand-written source (AppConfigApiServiceTest covers the wire).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateControllerTest {
    private val asked = mutableListOf<String>()
    private var served: AppResult<ServedConfig> = served(min = null, latest = null)
    private val signal = UpgradeRequiredSignal()
    private val offers = MemoryOffers()
    private val clock = FixedClock()

    private fun TestScope.controller(version: String? = "1.4.0"): AppUpdateController =
        AppUpdateController(
            api = { platform -> served.also { asked += platform } },
            signal = signal,
            offers = offers,
            appVersion = version,
            platform = "android",
            scope = backgroundScope,
            clock = clock,
        ).also { updates ->
            // As the app's roots do: the state is kept up while something draws it.
            backgroundScope.launch { updates.state.collect {} }
            backgroundScope.launch { updates.blocked.collect {} }
            runCurrent()
        }

    /** [AppUpdateController.check], and the state caught up with its answer. */
    private fun TestScope.check(updates: AppUpdateController) {
        updates.check()
        runCurrent()
    }

    @Test
    fun `asks for its own platform`() =
        runTest {
            check(controller())

            assertEquals(listOf("android"), asked)
        }

    @Test
    fun `nothing set - nothing forced or offered`() =
        runTest {
            val updates = controller()
            check(updates)

            assertEquals(AppUpdateState.None, updates.state.value)
            assertFalse(updates.blocked.value)
        }

    @Test
    fun `below the minimum - blocked - with the server's store page`() =
        runTest {
            served = served(min = "1.5.0", latest = "1.6.0")
            val updates = controller()
            check(updates)

            assertEquals(AppUpdateState.Required(STORE_URL), updates.state.value)
            assertTrue(updates.blocked.value)
        }

    @Test
    fun `the minimum itself passes - the newest is offered once - until answered`() =
        runTest {
            served = served(min = "1.4", latest = "1.6.0")
            val updates = controller(version = "1.4.0-local")
            check(updates)
            assertEquals(AppUpdateState.Offered("1.6.0", STORE_URL), updates.state.value)

            updates.answerOffer("1.6.0")
            runCurrent()
            assertEquals(AppUpdateState.None, updates.state.value)
            assertEquals("1.6.0", offers.answered.value)
        }

    @Test
    fun `a newer version than the one answered is offered again`() =
        runTest {
            offers.answered.value = "1.5.0"
            served = served(min = null, latest = "1.6.0")
            val updates = controller()
            check(updates)

            assertIs<AppUpdateState.Offered>(updates.state.value)
        }

    @Test
    fun `a forced update is never offered as well`() =
        runTest {
            served = served(min = "2.0.0", latest = "2.1.0")
            val updates = controller()
            check(updates)

            assertIs<AppUpdateState.Required>(updates.state.value)
        }

    @Test
    fun `a 426 from any call blocks at once - with the store page it named`() =
        runTest {
            val updates = controller()
            signal.raise("https://store.example/seero")
            runCurrent()

            assertEquals(AppUpdateState.Required("https://store.example/seero"), updates.state.value)
            assertTrue(updates.blocked.value)
        }

    @Test
    fun `launch and resume ask at most hourly - unless blocked`() =
        runTest {
            val updates = controller()
            check(updates)
            clock.now += 30.minutes
            check(updates)
            assertEquals(1, asked.size, "a resume within the hour does not ask again")

            clock.now += 31.minutes
            check(updates)
            assertEquals(2, asked.size)

            signal.raise(null)
            served = served(min = "2.0.0", latest = null)
            check(updates)
            check(updates)
            assertEquals(4, asked.size, "blocked: every resume asks")
        }

    @Test
    fun `the minimum cleared on the server lets a blocked app through`() =
        runTest {
            served = served(min = "9.0.0", latest = null)
            val updates = controller()
            check(updates)
            signal.raise(null)
            runCurrent()
            assertTrue(updates.blocked.value)

            served = served(min = null, latest = null)
            check(updates)

            assertFalse(updates.blocked.value)
            assertNull(signal.required.value, "the earlier 426 no longer stands")
        }

    @Test
    fun `a cached config from before the 426 does not lift the gate - a newer one does`() =
        runTest {
            val refusedAt = Instant.parse("2026-12-14T10:00:05Z")
            val updates = controller()
            signal.raise(null, refusedAt)
            runCurrent()

            served = served(min = null, latest = null, at = Instant.parse("2026-12-14T09:58:00Z"))
            check(updates)
            assertTrue(updates.blocked.value, "max-age=300: a cache may hand out the answer from before the raise")

            served = served(min = null, latest = null, at = Instant.parse("2026-12-14T10:06:00Z"))
            check(updates)
            assertFalse(updates.blocked.value)
        }

    @Test
    fun `a failed read changes nothing - and the next resume asks again`() =
        runTest {
            val updates = controller()
            signal.raise(null)
            served = AppResult.Failure(AppError.Network)
            check(updates)
            assertTrue(updates.blocked.value)

            clock.now += 1.minutes
            served = served(min = null, latest = null)
            check(updates)
            assertEquals(2, asked.size)
            assertFalse(updates.blocked.value)
        }

    @Test
    fun `a version it cannot read is never blocked by the config - as the server never gates it`() =
        runTest {
            served = served(min = "9.0.0", latest = "9.1.0")
            val updates = controller(version = null)
            check(updates)

            assertEquals(AppUpdateState.None, updates.state.value)
        }

    private class MemoryOffers : UpdateOfferStore {
        val answered = MutableStateFlow<String?>(null)
        override val answeredVersion: Flow<String?> = answered

        override suspend fun answer(version: String) {
            answered.value = version
        }
    }

    private companion object {
        const val STORE_URL = "https://play.google.com/store/apps/details?id=eg.seero.app"

        fun served(
            min: String?,
            latest: String?,
            at: Instant? = null,
        ): AppResult<ServedConfig> = AppResult.Success(ServedConfig(AppConfigDto("android", min, latest, STORE_URL), at))
    }
}
