package eg.seero.feature.tripdetails.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.tripdetails.presentation.TripDetailScreen

/*
 * The trip page's public surface: its destination for the app's NavHost, and how to reach it. What happens
 * *after* the trip page (booking, the host page, every review) is the caller's lambda, so this feature never
 * imports another feature (split from feature:trips, M3-M16).
 *
 * M3-M12: the page moves with the app's one screen transition, which the NavHost sets; it draws on an opaque
 * page ([SeeroDestination]), which also hands its scope down for the host row's morph.
 */

/**
 * [onContinue] gets the trip and the picked date (a UUID string, as the contract has it); it is only
 * called for a bookable date. MPC-M1: with them the link's promo code ([TripDetailRoute.promoCode]), null without one.
 *
 * M4-M10: [onHostClick] opens the host's page from the host card (only when the server sent the host's
 * slug), usually feature:host's `navigateToHostProfile`. Between the trip page and the host page the card's
 * row grows into the page's header.
 *
 * M4-M11: [onSeeAllReviews] opens every review of the trip [slug][TripDetailRoute.slug] (with the trip's title)
 * from "See all reviews" under the previews (shown only when the trip counts more reviews than it previews),
 * usually feature:reviews' `navigateToReviews`.
 *
 * M3-M5: [pushPrompt] is placed right after a successful waiting-list join (usually feature:notifications'
 * `PushPromptSlot`, the push pre-prompt); it calls `onDone` when answered or not needed, and is removed then. Null:
 * no prompt. The route's `date` / `placeOpened` open the page on a linked date (see [TripDetailRoute]).
 *
 * MP-M1: [onSignIn] opens the sign-in sheet when a guest taps the heart.
 *
 * MP-M2/MP-M3: [onTravellerClick] opens a reviewer's profile page from their name, usually feature:settings'
 * `navigateToTravellerProfile`: with the review's `authorPublicId`, or null for a private author ("This account is
 * private", shown without a request).
 */
fun NavGraphBuilder.tripDetailScreen(
    onBack: () -> Unit,
    onContinue: (slug: String, departureId: String, promoCode: String?) -> Unit,
    onHostClick: ((HostLink) -> Unit)? = null,
    onSeeAllReviews: ((slug: String, title: String) -> Unit)? = null,
    pushPrompt: (@Composable (onDone: () -> Unit) -> Unit)? = null,
    onSignIn: () -> Unit,
    onTravellerClick: ((publicId: String?) -> Unit)? = null,
) {
    composable<TripDetailRoute> { entry ->
        val route = entry.toRoute<TripDetailRoute>()
        val slug = route.slug
        SeeroDestination(this) {
            TripDetailScreen(
                slug = slug,
                date = route.date,
                placeOpened = route.placeOpened,
                pushPrompt = pushPrompt,
                onSignIn = onSignIn,
                onBack = onBack,
                onContinue = { tripSlug, departureId -> onContinue(tripSlug, departureId, route.promoCode) },
                // Null when the app wires no host page: the card then stays as it was, not tappable.
                onHostClick =
                    onHostClick?.let { open ->
                        { host -> host.slug?.let { open(HostLink(it, host.name, host.avatar?.url)) } }
                    },
                // Null when the app wires no reviews page: no "See all reviews".
                onSeeAllReviews = onSeeAllReviews?.let { open -> { title -> open(slug, title) } },
                // Null when the app wires no profile page: every reviewer's name stays plain text (MP-M2).
                onTravellerClick = onTravellerClick,
            )
        }
    }
}

/** What a trip page's host card hands to [tripDetailScreen]'s `onHostClick`: the host's slug and what the card showed. */
data class HostLink(
    val slug: String,
    val name: String? = null,
    val avatar: String? = null,
)

fun NavController.navigateToTripDetail(
    slug: String,
    builder: NavOptionsBuilder.() -> Unit = {},
) = navigate(TripDetailRoute(slug), builder)

/** The trip page as [route] names it: a linked date and whether a place opened on it (M3-M5). */
fun NavController.navigateToTripDetail(
    route: TripDetailRoute,
    builder: NavOptionsBuilder.() -> Unit = {},
) = navigate(route, builder)
