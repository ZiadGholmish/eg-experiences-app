package eg.seero.feature.auth.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.auth.data.ContactHint
import eg.seero.feature.auth.presentation.SignInScreen
import kotlinx.serialization.Serializable

/**
 * The sign-in sheet (M3-M0), pushed over whatever asked for it; the bar hides under it.
 *
 * [contactName] and [contactPhone] (GAP-M1, user 2026-12-18 "ask for name and phone once"): what the person already
 * typed for the booking that asked for this sign-in. A first sign-in's "One more step" fills the account's missing
 * fields from them instead of asking for them blank. Null from every other entry point.
 */
@Serializable
data class SignInRoute(
    val contactName: String? = null,
    val contactPhone: String? = null,
)

/**
 * The sign-in sheet. [onDone]: signed in, usually back to where it was opened from, which now reads the
 * signed-in session itself (a first sign-in's name and phone are asked in [CompleteProfileSheetSlot]
 * since M3-M0b). [onClose]: left signed out.
 */
fun NavGraphBuilder.signInScreen(
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    composable<SignInRoute> { entry ->
        val route = entry.toRoute<SignInRoute>()
        val hint = ContactHint.of(route.contactName, route.contactPhone)
        SeeroDestination(this) { SignInScreen(onDone = onDone, onClose = onClose, hint = hint) }
    }
}

/** [contactName] / [contactPhone]: see [SignInRoute]; only checkout passes them. */
fun NavController.navigateToSignIn(
    contactName: String? = null,
    contactPhone: String? = null,
    builder: NavOptionsBuilder.() -> Unit = { launchSingleTop = true },
) = navigate(SignInRoute(contactName, contactPhone), builder)
