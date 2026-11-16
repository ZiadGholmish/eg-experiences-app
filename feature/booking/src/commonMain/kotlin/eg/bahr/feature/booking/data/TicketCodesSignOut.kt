package eg.bahr.feature.booking.data

import co.touchlab.kermit.Logger
import eg.bahr.core.datastore.TicketCodeStore
import eg.bahr.core.network.auth.AuthSession
import eg.bahr.core.network.auth.SessionState
import eg.bahr.feature.booking.di.BookingSessionCleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Clears [tickets] each time [session] reads signed out: at launch with nobody signed in, and on every sign-out, before
 * anyone else can sign in. Nothing to clear is no write ([TicketCodeStore.clear] reads first).
 */
internal class TicketCodesSignOut(
    private val session: AuthSession,
    private val tickets: TicketCodeStore,
) : BookingSessionCleanup {
    override fun start(scope: CoroutineScope) {
        scope.launch {
            // The state stays Unknown until the secure store is read; reading it here makes a signed-out launch count.
            session.load()
            session.state.filter { it == SessionState.SignedOut }.collect {
                try {
                    tickets.clear()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failed: Exception) {
                    Logger.withTag(LOG_TAG).w(failed) { "Could not forget the kept boarding codes on sign-out" }
                }
            }
        }
    }

    private companion object {
        const val LOG_TAG = "TicketCodesSignOut"
    }
}
