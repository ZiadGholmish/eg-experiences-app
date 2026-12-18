package eg.seero.core.network.connectivity

import eg.seero.core.common.network.Connectivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_get_main_queue

/**
 * [Connectivity] from the system's `NWPathMonitor` (MO-M3), bound once by `:composeApp`'s iOS entry point and followed
 * for the life of the process. Online means the current path is satisfied.
 *
 * Starts online: the monitor answers within moments of starting, and starting offline would flash the offline banner
 * and the disabled actions on every launch with a connection. A launch with none says so on the monitor's first answer.
 */
class IosConnectivity : Connectivity {
    private val state = MutableStateFlow(true)
    override val online: StateFlow<Boolean> = state.asStateFlow()

    // Held for the life of the object: the monitor stops when nothing references it.
    private val monitor = nw_path_monitor_create()

    init {
        nw_path_monitor_set_update_handler(monitor) { path -> state.value = nw_path_get_status(path) == nw_path_status_satisfied }
        nw_path_monitor_set_queue(monitor, dispatch_get_main_queue())
        nw_path_monitor_start(monitor)
    }
}
