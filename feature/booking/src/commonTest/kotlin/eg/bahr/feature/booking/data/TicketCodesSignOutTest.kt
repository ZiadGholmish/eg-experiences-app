package eg.bahr.feature.booking.data

import eg.bahr.core.common.auth.AuthTokens
import eg.bahr.core.common.auth.SessionStore
import eg.bahr.core.common.auth.StoredSession
import eg.bahr.core.datastore.StoredTicketCode
import eg.bahr.core.datastore.TicketCodeStore
import eg.bahr.core.network.auth.AuthSession
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * M5-M4 review #2: the kept boarding codes go the moment nobody is signed in, without the ticket page being opened, so
 * the next account on the phone never finds the last one's. `runCurrent`, not `advanceUntilIdle`: the collector runs in
 * `backgroundScope`, whose work `advanceUntilIdle` does not wait for.
 */
class TicketCodesSignOutTest {
    private val store = MemoryTicketCodes()

    @Test
    fun `signed in - codes kept - signing out forgets them all`() =
        runTest {
            val session = AuthSession(Secure(signedIn))
            store.codes += code("BRL-1")
            store.codes += code("BRL-2")

            TicketCodesSignOut(session, store).start(backgroundScope)
            runCurrent()
            assertEquals(2, store.codes.size, "kept while signed in")

            session.signOut()
            runCurrent()

            assertTrue(store.codes.isEmpty())
        }

    @Test
    fun `a launch with nobody signed in forgets what an earlier sign-in left`() =
        runTest {
            store.codes += code("BRL-1")

            TicketCodesSignOut(AuthSession(Secure(null)), store).start(backgroundScope)
            runCurrent()

            assertTrue(store.codes.isEmpty())
        }

    private fun code(ref: String) = StoredTicketCode(ref, "AQEB-$ref", "2026-11-21T00:00:00+02:00", "2026-11-22T00:00:00+02:00")

    private class MemoryTicketCodes : TicketCodeStore {
        val codes = mutableListOf<StoredTicketCode>()

        override suspend fun code(ref: String): StoredTicketCode? = codes.lastOrNull { it.ref == ref }

        override suspend fun save(
            code: StoredTicketCode,
            now: Instant,
        ) {
            codes.removeAll { it.ref == code.ref }
            codes += code
        }

        override suspend fun remove(ref: String) {
            codes.removeAll { it.ref == ref }
        }

        override suspend fun clear() = codes.clear()
    }

    private class Secure(
        private var session: StoredSession?,
    ) : SessionStore {
        override suspend fun read(): StoredSession? = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private companion object {
        val signedIn =
            StoredSession(
                tokens =
                    AuthTokens(
                        accessToken = "access",
                        accessTokenExpiresAt = "2099-01-01T00:00:00Z",
                        refreshToken = "refresh",
                        refreshTokenExpiresAt = "2099-01-01T00:00:00Z",
                    ),
            )
    }
}
