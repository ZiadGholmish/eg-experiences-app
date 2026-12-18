package eg.seero.core.testing

import eg.seero.core.common.network.Connectivity
import kotlinx.coroutines.flow.MutableStateFlow

/** A [Connectivity] a test turns on and off (MO-M3). */
class FakeConnectivity(
    online: Boolean = true,
) : Connectivity {
    override val online = MutableStateFlow(online)

    fun goOffline() {
        online.value = false
    }

    fun goOnline() {
        online.value = true
    }
}
