package eg.seero.feature.guide.data

import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.guide.di.GuideSessionCleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Forgets the guide profile kept in memory each time [session] reads signed out (MG-M1 review #1), the way
 * `StoredBookingsSignOut` forgets the kept bookings: the last account's name, WhatsApp number and invite code do not stay
 * in the process for the next one. The repository's sign-in key covers a sign-out this misses.
 */
internal class GuideSignOut(
    private val session: AuthSession,
    private val repository: GuideRepository,
) : GuideSessionCleanup {
    override fun start(scope: CoroutineScope) {
        scope.launch {
            session.state.filter { it == SessionState.SignedOut }.collect { repository.clear() }
        }
    }
}
