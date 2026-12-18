package eg.seero.feature.booking.data

import co.touchlab.kermit.Logger
import eg.seero.core.database.BookingStore
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.booking.di.BookingSessionCleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * The bookings kept on the phone (MO-M1) and their boarding codes (MO-M2, the same store) are the signed-in account's:
 * [store] is cleared each time [session] reads signed out (at launch with nobody signed in, every sign-out, a refused
 * refresh, and account deletion, which ends the sign-in too), before anyone else can sign in. Past trips beyond the
 * retention and codes past their day are pruned once per launch, and [forgetLegacyCodes] drops the codes an older
 * version kept in preferences (M5-M4).
 */
internal class StoredBookingsSignOut(
    private val session: AuthSession,
    private val store: BookingStore,
    private val forgetLegacyCodes: suspend () -> Unit = {},
) : BookingSessionCleanup {
    override fun start(scope: CoroutineScope) {
        scope.launch {
            safely("forget the boarding codes an older version kept") { forgetLegacyCodes() }
            // The state stays Unknown until the secure store is read; reading it here makes a signed-out launch count.
            session.load()
            safely("prune the kept bookings") { store.prune() }
            session.state.filter { it == SessionState.SignedOut }.collect {
                safely("forget the kept bookings on sign-out") { store.clearAccount() }
            }
        }
    }

    private suspend fun safely(
        what: String,
        block: suspend () -> Unit,
    ) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not $what" }
        }
    }

    private companion object {
        const val LOG_TAG = "StoredBookingsSignOut"
    }
}
