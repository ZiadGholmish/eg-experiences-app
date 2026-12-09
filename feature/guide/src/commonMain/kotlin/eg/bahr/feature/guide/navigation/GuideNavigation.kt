package eg.bahr.feature.guide.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import eg.bahr.core.designsystem.theme.BahrDestination
import eg.bahr.feature.guide.presentation.GuideDaysScreen
import eg.bahr.feature.guide.presentation.GuideFormScreen
import eg.bahr.feature.guide.presentation.GuideScreen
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

/** The guide page. [onEdit] opens [guideFormScreen], [onDays] [guideDaysScreen]; [onBack] goes back to Profile. */
fun NavGraphBuilder.guideScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDays: () -> Unit,
) {
    composable<GuideRoute> {
        BahrDestination(this) { GuideScreen(onBack = onBack, onEdit = onEdit, onDays = onDays) }
    }
}

/** The profile's form. [onBack] leaves it unsaved; [onDone] after a save (the guide page, under it, then says so). */
fun NavGraphBuilder.guideFormScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideFormRoute> {
        BahrDestination(this) { GuideFormScreen(onBack = onBack, onDone = onDone) }
    }
}

/** The days calendar. [onBack] leaves it unsaved; [onDone] after a save. */
fun NavGraphBuilder.guideDaysScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideDaysRoute> {
        BahrDestination(this) { GuideDaysScreen(onBack = onBack, onDone = onDone) }
    }
}

fun NavController.navigateToGuide() = navigate(GuideRoute) { launchSingleTop = true }

fun NavController.navigateToGuideForm() = navigate(GuideFormRoute) { launchSingleTop = true }

fun NavController.navigateToGuideDays() = navigate(GuideDaysRoute) { launchSingleTop = true }

/** Back to the guide page from the form or the calendar (a save done). */
fun NavController.popToGuide() = popBackStack(GuideRoute, inclusive = false)
