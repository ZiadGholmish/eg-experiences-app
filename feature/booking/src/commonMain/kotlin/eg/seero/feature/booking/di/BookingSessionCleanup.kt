package eg.seero.feature.booking.di

import kotlinx.coroutines.CoroutineScope

/**
 * Forgets the bookings (MO-M1) and their boarding codes (M5-M4, MO-M2) kept on the phone as soon as nobody is signed in, for the
 * life of the process. A code boards whoever shows it, and a booking carries the host's phone and what was paid, so the
 * last account's must not wait on this phone for the next one. Started once by `:composeApp` at launch, next to the
 * install's registration.
 */
fun interface BookingSessionCleanup {
    fun start(scope: CoroutineScope)
}
