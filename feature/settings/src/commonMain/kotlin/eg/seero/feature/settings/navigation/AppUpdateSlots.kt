package eg.seero.feature.settings.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eg.seero.feature.settings.presentation.UpdateOfferBanner
import eg.seero.feature.settings.presentation.UpdateRequiredGate

/**
 * The forced update (MU-M1): "Time to update Seero" with the store button, full screen, while [AppUpdates.blocked];
 * nothing otherwise. :composeApp lays it over a tab (its bar included) whenever the tab is not My trips opened from here:
 * [onMyTickets] is the screen's "My tickets", which should show My trips with its offline tickets.
 */
@Composable
fun UpdateRequiredSlot(
    onMyTickets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UpdateRequiredGate(onMyTickets = onMyTickets, modifier = modifier)
}

/**
 * The offered update's banner (MU-M1), once per new version, or (Android) "The update is ready" once it has downloaded;
 * nothing otherwise. For a tab's root, at the bottom above the bar: [modifier] places it.
 */
@Composable
fun UpdateOfferSlot(modifier: Modifier = Modifier) {
    UpdateOfferBanner(modifier = modifier)
}
