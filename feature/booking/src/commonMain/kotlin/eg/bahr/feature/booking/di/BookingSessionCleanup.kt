package eg.bahr.feature.booking.di

import kotlinx.coroutines.CoroutineScope

/**
 * Forgets the boarding codes kept on the phone (M5-M4) as soon as nobody is signed in, for the life of the process. A
 * code boards whoever shows it, so the last account's codes must not wait on this phone for the next one. Started
 * once by `:composeApp` at launch, next to the install's registration.
 */
fun interface BookingSessionCleanup {
    fun start(scope: CoroutineScope)
}
