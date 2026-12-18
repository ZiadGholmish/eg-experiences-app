package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.FakeSessionStore
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * MO-M1: the bookings kept on the phone (and since MO-M2 their boarding codes, the same store's clear) go the moment nobody is signed in (sign-out, account deletion, a refused
 * refresh: each ends the sign-in), also at a launch with nobody signed in. `runCurrent`: the collector runs in
 * `backgroundScope`, whose work `advanceUntilIdle` does not wait for.
 */
class StoredBookingsSignOutTest {
    private val store = FakeBookingStore()

    @Test
    fun `signed in - kept - signing out clears them - deleting the account too`() =
        runTest {
            val session = AuthSession(FakeSessionStore(SIGNED_IN))
            StoredBookingsSignOut(session, store).start(backgroundScope)
            runCurrent()
            assertEquals(0, store.clears, "signed in: kept")

            session.signOut()
            runCurrent()
            assertEquals(1, store.clears)

            session.signedIn(SIGNED_IN.tokens, "Sara", profileComplete = true, providers = listOf("google"))
            runCurrent()
            // Account deletion ends the sign-in without the server's sign-out (deleteMe revoked everything).
            session.clear()
            runCurrent()
            assertEquals(2, store.clears)
        }

    @Test
    fun `a launch with nobody signed in clears what a killed sign-out left`() =
        runTest {
            StoredBookingsSignOut(AuthSession(FakeSessionStore(null)), store).start(backgroundScope)
            runCurrent()

            assertEquals(1, store.clears)
        }

    @Test
    fun `a broken store does not stop the next sign-out from clearing`() =
        runTest {
            val session = AuthSession(FakeSessionStore(SIGNED_IN))
            StoredBookingsSignOut(session, store).start(backgroundScope)
            runCurrent()

            store.failing = true
            session.signOut()
            runCurrent()
            store.failing = false
            session.signedIn(SIGNED_IN.tokens, "Sara", profileComplete = true, providers = listOf("google"))
            runCurrent()
            session.signOut()
            runCurrent()

            assertEquals(1, store.clears, "the failed clear is logged; the next one still runs")
        }

    @Test
    fun `the boarding codes an older version kept in preferences go once at launch - signed in or not`() =
        runTest {
            var forgotten = 0
            StoredBookingsSignOut(
                AuthSession(FakeSessionStore(SIGNED_IN)),
                store,
                forgetLegacyCodes = { forgotten++ },
            ).start(backgroundScope)
            runCurrent()

            assertEquals(1, forgotten)
            assertEquals(0, store.clears, "signed in: the account's own codes and bookings stay")
        }

    private companion object {
        val SIGNED_IN =
            StoredSession(AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"), accountName = "Sara")
    }
}
