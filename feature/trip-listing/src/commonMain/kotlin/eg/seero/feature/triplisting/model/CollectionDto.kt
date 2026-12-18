package eg.seero.feature.triplisting.model

import eg.seero.core.catalog.model.ImageDto
import kotlinx.serialization.Serializable

/**
 * openapi `Collection` (`getCollection`, MC-B1): a campaign, i.e. a list of trips staff picked, with its own page and
 * link. The header (everything but [trips]) is the same on every page. [startsAt]/[endsAt] are kept as the server's
 * strings: the page shows neither, and an ended campaign is the server's NOT_FOUND, never the app's clock.
 */
@Serializable
internal data class CollectionDto(
    val slug: String,
    val title: String,
    val text: String? = null,
    val hero: ImageDto? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
    /** `https://<site>/c/{slug}`: the web page and the app link, what Share sends. */
    val shareUrl: String,
    val trips: TripCardPageDto = TripCardPageDto(),
)
