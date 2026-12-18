package eg.seero.feature.triplisting.data

import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.FixedClock
import kotlin.time.Clock

/**
 * The view models' waiting-list memory over [store] (empty by default) at [clock] (fixed by default).
 * The fakes are core:testing's (M4-M7); this helper stays here because [WaitlistMemory] is core:catalog's.
 */
internal fun waitlistMemory(
    store: FakeWaitlistJoinsStore = FakeWaitlistJoinsStore(),
    clock: Clock = FixedClock(),
) = WaitlistMemory(store, clock)
