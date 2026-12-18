package eg.seero.core.network.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import eg.seero.core.common.network.Connectivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [Connectivity] from Android's default network (MO-M3), bound once per process by `:composeApp`'s Android entry point
 * and followed for the life of the process (the callback is never unregistered: the app's one listener).
 *
 * Online means the default network has the `INTERNET` capability. Not `VALIDATED` too: a network the platform could not
 * validate (some captive or filtered networks) often still reaches our server, and an "offline" said wrongly would keep
 * the traveller from paying or cancelling. A network that truly cannot reach us fails the request, which the screens
 * handle as before. The first value is read at once from the active network: in airplane mode no callback ever comes.
 */
class AndroidConnectivity(
    context: Context,
) : Connectivity {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(manager.activeNetwork?.let(::usable) ?: false)
    override val online: StateFlow<Boolean> = state.asStateFlow()

    /** The default network the last answer was about: a late `onLost` for one already replaced must not say offline. */
    @Volatile
    private var current: Network? = null

    init {
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    current = network
                    state.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(network: Network) {
                    // A false "offline" would disable paying and cancelling: only the network we follow going counts.
                    if (current == null || network == current) {
                        current = null
                        state.value = false
                    }
                }
            },
        )
    }

    private fun usable(network: Network): Boolean =
        manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}
