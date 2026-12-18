package eg.seero.feature.guide.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.guide.presentation.GuideAssignmentsScreen
import eg.seero.feature.guide.presentation.GuideDaysScreen
import eg.seero.feature.guide.presentation.GuideDepartureScreen
import eg.seero.feature.guide.presentation.GuideFormScreen
import eg.seero.feature.guide.presentation.GuideScanScreen
import eg.seero.feature.guide.presentation.GuideScreen
import kotlinx.serialization.Serializable

/** Work as a trip guide (MG-M1), pushed from Profile. */
@Serializable
data object GuideRoute

/** The guide profile's form: creates one when the account has none, edits it otherwise. */
@Serializable
data object GuideFormRoute

/** The days the guide can't work. */
@Serializable
data object GuideDaysRoute

/**
 * Guide mode's Assignments (MG-M2): requests to answer, accepted dates, past ones. [focusId] names the assignment a
 * tapped `guide_assignment` push is about: the list scrolls to it and outlines it.
 */
@Serializable
data class GuideAssignmentsRoute(
    val focusId: String? = null,
)

/** One accepted date: manifest-lite, the host's contact, the meeting point, the group link. */
@Serializable
data class GuideDepartureRoute(
    val departureId: String,
)

/** Scanning tickets on an accepted date (core:designsystem's TicketScanner, host mode's M5-M5 scanner). */
@Serializable
data class GuideScanRoute(
    val departureId: String,
)

/**
 * The guide page. [onEdit] opens [guideFormScreen], [onDays] [guideDaysScreen], [onAssignments] [guideAssignmentsScreen];
 * [onBack] goes back to Profile.
 */
fun NavGraphBuilder.guideScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDays: () -> Unit,
    onAssignments: () -> Unit,
) {
    composable<GuideRoute> {
        SeeroDestination(this) { GuideScreen(onBack = onBack, onEdit = onEdit, onDays = onDays, onAssignments = onAssignments) }
    }
}

/**
 * Assignments. [onOpenDeparture] opens an accepted date ([navigateToGuideDeparture]); [onSignedOut]: the sign-in ended
 * (nothing of guide mode stays on screen), usually a pop.
 */
fun NavGraphBuilder.guideAssignmentsScreen(
    onBack: () -> Unit,
    onOpenDeparture: (departureId: String) -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideAssignmentsRoute> { entry ->
        val route = entry.toRoute<GuideAssignmentsRoute>()
        SeeroDestination(this) {
            GuideAssignmentsScreen(
                focusId = route.focusId,
                onBack = onBack,
                onOpenDeparture = onOpenDeparture,
                onSignedOut = onSignedOut,
            )
        }
    }
}

/** An accepted date. [onScan] opens its scanner ([navigateToGuideScan]); the date is read again on the way back. */
fun NavGraphBuilder.guideDepartureScreen(
    onBack: () -> Unit,
    onScan: (departureId: String) -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideDepartureRoute> { entry ->
        val route = entry.toRoute<GuideDepartureRoute>()
        SeeroDestination(this) {
            GuideDepartureScreen(
                departureId = route.departureId,
                onBack = onBack,
                onScan = { onScan(route.departureId) },
                onSignedOut = onSignedOut,
            )
        }
    }
}

/** The scanner of one accepted date. */
fun NavGraphBuilder.guideScanScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideScanRoute> { entry ->
        val route = entry.toRoute<GuideScanRoute>()
        SeeroDestination(this) { GuideScanScreen(departureId = route.departureId, onBack = onBack, onSignedOut = onSignedOut) }
    }
}

/** The profile's form. [onBack] leaves it unsaved; [onDone] after a save (the guide page, under it, then says so). */
fun NavGraphBuilder.guideFormScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideFormRoute> {
        SeeroDestination(this) { GuideFormScreen(onBack = onBack, onDone = onDone) }
    }
}

/** The days calendar. [onBack] leaves it unsaved; [onDone] after a save. */
fun NavGraphBuilder.guideDaysScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideDaysRoute> {
        SeeroDestination(this) { GuideDaysScreen(onBack = onBack, onDone = onDone) }
    }
}

fun NavController.navigateToGuide() = navigate(GuideRoute) { launchSingleTop = true }

fun NavController.navigateToGuideForm() = navigate(GuideFormRoute) { launchSingleTop = true }

fun NavController.navigateToGuideDays() = navigate(GuideDaysRoute) { launchSingleTop = true }

fun NavController.navigateToGuideAssignments(focusId: String? = null) = navigate(GuideAssignmentsRoute(focusId)) { launchSingleTop = true }

fun NavController.navigateToGuideDeparture(departureId: String) = navigate(GuideDepartureRoute(departureId)) { launchSingleTop = true }

fun NavController.navigateToGuideScan(departureId: String) = navigate(GuideScanRoute(departureId)) { launchSingleTop = true }

/**
 * Guide mode's sign-in ended (a sign-out elsewhere): every guide-mode screen leaves, down to the guide page's caller.
 * A stack without the guide page (opened from a push) just goes back to what is under guide mode.
 */
fun NavController.leaveGuideMode() {
    while (currentBackStackEntry?.destination?.let { d ->
            d.hasRoute(GuideAssignmentsRoute::class) || d.hasRoute(GuideDepartureRoute::class) || d.hasRoute(GuideScanRoute::class)
        } == true
    ) {
        if (!popBackStack()) return
    }
}

/** Back to the guide page from the form or the calendar (a save done). */
fun NavController.popToGuide() = popBackStack(GuideRoute, inclusive = false)
