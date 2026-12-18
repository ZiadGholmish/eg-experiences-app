package eg.seero.feature.triplisting.navigation

import kotlinx.serialization.Serializable

/**
 * The category page (M4-M1b): trips of [category], with filter chips. [title] is the label the opener
 * already has, shown until the page's facets name the category (null from a banner). [sharedKey] is
 * the Home element that morphs into the header (M4-M6), null when none does.
 */
@Serializable
data class CategoryTripsRoute(
    val category: String,
    val title: String? = null,
    val sharedKey: String? = null,
)

/**
 * A Home row's "See all": every trip of section [sectionId]. [title] is the row's heading; [sharedKey]
 * the row title that morphs into the page's heading (M4-M6).
 */
@Serializable
data class SectionTripsRoute(
    val sectionId: String,
    val title: String? = null,
    val sharedKey: String? = null,
)

/**
 * A campaign's page (MC-M1): the trips staff picked for collection [slug]. [title] is the opener's (a Home row's) until
 * the page names it, null from a banner or a link; [sharedKey] the row title that morphs into the heading (M4-M6).
 */
@Serializable
data class CollectionRoute(
    val slug: String,
    val title: String? = null,
    val sharedKey: String? = null,
    /** MPC-M1: the campaign link's promo code (`/c/{slug}?code=`), handed to every trip opened from the page. */
    val promoCode: String? = null,
)

/** Account → Liked trips (MP-M1): the signed-in account's liked trips, newest like first. */
@Serializable
data object LikedTripsRoute
