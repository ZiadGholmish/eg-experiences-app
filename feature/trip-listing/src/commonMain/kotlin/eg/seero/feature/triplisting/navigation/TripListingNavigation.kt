package eg.seero.feature.triplisting.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.triplisting.presentation.CategoryTripsScreen
import eg.seero.feature.triplisting.presentation.CollectionScreen
import eg.seero.feature.triplisting.presentation.LikedTripsScreen
import eg.seero.feature.triplisting.presentation.SectionTripsScreen

/*
 * The trip lists' public surface (split from feature:trips, M3-M16): the category page, a Home row's "See all" and a
 * campaign's page (MC-M1),
 * for the app's NavHost, and how to reach them. A trip tapped in them is the caller's lambda, so this feature never
 * imports another feature.
 *
 * M3-M12: every page here moves with the app's one screen transition, which the NavHost sets; each draws
 * on an opaque page ([SeeroDestination]), which also hands its scope down for the header morphs.
 */

/**
 * The category page (M4-M1b). Back is [onBack]; Home under it keeps its scroll position, because its
 * list state is saved with its back-stack entry. [onSignIn] (MP-M1) opens the sign-in sheet when a guest taps a heart.
 */
fun NavGraphBuilder.categoryTripsScreen(
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    onSignIn: () -> Unit,
) {
    pageWithHeaderMorph<CategoryTripsRoute> { entry ->
        val route = entry.toRoute<CategoryTripsRoute>()
        CategoryTripsScreen(
            category = route.category,
            title = route.title,
            onBack = onBack,
            onTripClick = onTripClick,
            sharedKey = route.sharedKey,
            onSignIn = onSignIn,
        )
    }
}

/** A Home row's "See all" list (M4-M1b). [onSignIn] as on [categoryTripsScreen]. */
fun NavGraphBuilder.sectionTripsScreen(
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    onSignIn: () -> Unit,
) {
    pageWithHeaderMorph<SectionTripsRoute> { entry ->
        val route = entry.toRoute<SectionTripsRoute>()
        SectionTripsScreen(
            sectionId = route.sectionId,
            title = route.title,
            onBack = onBack,
            onTripClick = onTripClick,
            sharedKey = route.sharedKey,
            onSignIn = onSignIn,
        )
    }
}

/**
 * A campaign's page (MC-M1), from a Home banner, a row's "See all" or the link `/c/{slug}`. [onHome] is "Back to Home"
 * on a campaign that has ended. [onSignIn] as on [categoryTripsScreen]. [onTripClick] gets the trip and, MPC-M1, the
 * campaign link's promo code ([CollectionRoute.promoCode]), null without one, for the trip page to hand on to booking.
 */
fun NavGraphBuilder.collectionScreen(
    onBack: () -> Unit,
    onHome: () -> Unit,
    onTripClick: (slug: String, promoCode: String?) -> Unit,
    onSignIn: () -> Unit,
) {
    pageWithHeaderMorph<CollectionRoute> { entry ->
        val route = entry.toRoute<CollectionRoute>()
        CollectionScreen(
            slug = route.slug,
            title = route.title,
            onBack = onBack,
            onHome = onHome,
            onTripClick = { slug -> onTripClick(slug, route.promoCode) },
            sharedKey = route.sharedKey,
            onSignIn = onSignIn,
        )
    }
}

/**
 * A page Home opens (M4-M6): its AnimatedVisibilityScope is handed down for the header morph
 * (`seeroSharedBounds`), on an opaque page ([SeeroDestination], M3-M12).
 */
private inline fun <reified T : Any> NavGraphBuilder.pageWithHeaderMorph(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry ->
        SeeroDestination(this) { content(entry) }
    }
}

/** [sharedKey]: the Home element that morphs into the page's header (feature:home's `HomeAction.OpenCategory.sharedKey`). */
fun NavController.navigateToCategoryTrips(
    category: String,
    title: String? = null,
    sharedKey: String? = null,
    builder: NavOptionsBuilder.() -> Unit = {},
) = navigate(CategoryTripsRoute(category, title, sharedKey), builder)

/** [sharedKey]: the Home row title that morphs into the page's heading (feature:home's `HomeAction.OpenSection.sharedKey`). */
fun NavController.navigateToSectionTrips(
    sectionId: String,
    title: String? = null,
    sharedKey: String? = null,
    builder: NavOptionsBuilder.() -> Unit = {},
) = navigate(SectionTripsRoute(sectionId, title, sharedKey), builder)

/** [sharedKey]: the Home row title that morphs into the campaign's heading (a "See all"); null from a banner or a link. */
fun NavController.navigateToCollection(
    slug: String,
    title: String? = null,
    sharedKey: String? = null,
    promoCode: String? = null,
    builder: NavOptionsBuilder.() -> Unit = {},
) = navigate(CollectionRoute(slug, title, sharedKey, promoCode), builder)

/**
 * Account → Liked trips (MP-M1), pushed from Profile. A card opens its trip ([onTripClick]); signed out, the page's
 * button and a heart open the sign-in sheet ([onSignIn]).
 */
fun NavGraphBuilder.likedTripsScreen(
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    onSignIn: () -> Unit,
) {
    composable<LikedTripsRoute> {
        SeeroDestination(this) { LikedTripsScreen(onBack = onBack, onTripClick = onTripClick, onSignIn = onSignIn) }
    }
}

/** Single-top: a double tap on Profile's row opens one list. */
fun NavController.navigateToLikedTrips() = navigate(LikedTripsRoute) { launchSingleTop = true }
