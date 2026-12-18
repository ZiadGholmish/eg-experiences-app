package eg.seero.core.common.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the phone has a usable connection now, as the platform says it (MO-M3): Android's default network with the
 * `INTERNET` capability (not `VALIDATED`: see `AndroidConnectivity`), iOS's `NWPathMonitor` path satisfied. Implemented per platform in core:network and bound by
 * each platform's entry point; here so core:testing can hold the one fake every module's tests use.
 *
 * A **hint**, never a verdict: a request is still sent while it says online (a captive portal, a dead server) and its
 * failure is what counts. It is used to say "You're offline" at once instead of after a timeout, to keep the actions
 * that need the server from being tapped for nothing, and to read again when the connection comes back.
 */
interface Connectivity {
    /** True while the platform has a usable connection; starts at the platform's current answer. */
    val online: StateFlow<Boolean>

    /** For screens and tests that have no platform behind them: always online, so nothing is gated. */
    object AlwaysOnline : Connectivity {
        override val online: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    }
}
