package eg.seero.feature.host.data

import eg.seero.core.catalog.data.HostListRepository
import eg.seero.core.catalog.data.TripListRepository
import eg.seero.core.common.result.AppResult
import eg.seero.feature.host.model.HostProfileDto

/**
 * The host page's data. Their trips are `listTrips` with `host`, from core:catalog's [TripListRepository]. An
 * interface so view-model tests can hand in a fake (the project uses hand-written fakes, no mocking library).
 *
 * MV-M1: also the hosts directory, `GET /hosts` (core:catalog's [HostListRepository], which search reads too), and
 * its kind-of-trip chips ([TripListRepository.tripCategories]).
 */
internal interface HostRepository :
    TripListRepository,
    HostListRepository {
    /** A host's public page (M4-M10). Their trips are [listTrips] with `host`. */
    suspend fun hostBySlug(slug: String): AppResult<HostProfileDto>
}

/**
 * A pass-through to [api], with `GET /trips` (which remembers every card it loads) from [lists] and `GET /hosts`
 * from [hosts].
 */
internal class DefaultHostRepository(
    private val api: HostApiService,
    private val lists: TripListRepository,
    private val hosts: HostListRepository,
) : HostRepository,
    TripListRepository by lists,
    HostListRepository by hosts {
    override suspend fun hostBySlug(slug: String): AppResult<HostProfileDto> = api.hostBySlug(slug)
}
