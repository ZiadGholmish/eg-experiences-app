package eg.seero.feature.guide.di

import kotlinx.coroutines.CoroutineScope

/**
 * Forgets the guide profile kept in memory as soon as nobody is signed in, for the life of the process (MG-M1 review #1).
 * Started once by `:composeApp` at launch, next to `BookingSessionCleanup`.
 */
fun interface GuideSessionCleanup {
    fun start(scope: CoroutineScope)
}
