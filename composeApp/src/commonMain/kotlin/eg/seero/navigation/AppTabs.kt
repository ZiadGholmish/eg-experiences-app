package eg.seero.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eg.seero.core.designsystem.components.SeeroNavigationBar
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.feature.auth.navigation.CompleteProfileSheetSlot
import org.jetbrains.compose.resources.stringResource

/**
 * The tab host where the bar is drawn in Compose (Android; iOS draws SwiftUI's `TabView` and hosts
 * [AppNavHost] per tab itself). M4-M8; the handoff's Material 3 bar since M3-M0b.
 *
 * Only the selected tab's NavHost is composed. The others are kept by a [rememberSaveableStateHolder]:
 * each tab's NavController (its back stack, view models included) and its screens' saveable state
 * (scroll positions) are saved when the tab is left and restored when it comes back. Edge to edge: the
 * bar pads itself above the gesture area, and the space it takes is consumed from the window insets
 * below it, so a screen's own navigation-bar padding is not added a second time; with the bar hidden
 * (a pushed screen) the screens get the whole window, as before tabs.
 */
@Composable
fun AppTabs(
    tabs: AppTabsState,
    appVersion: String,
    modifier: Modifier = Modifier,
    // My trips' badge (MV-M15): the booked trips still ahead, null or 0 for none. Read by the caller, so a test needs no
    // Koin graph for it.
    upcomingTrips: Int? = null,
    // What floats over every tab: "Complete your profile" (M3-M0b), after a sign-in without a name or
    // phone. A test leaves it out (it needs the Koin graph).
    overlay: @Composable () -> Unit = { CompleteProfileSheetSlot() },
    // What floats at the bottom of a tab's root, above the bar: the offered app update (MU-M1). Placed by [modifier].
    banner: @Composable (modifier: Modifier) -> Unit = {},
    // The tab's content; a test passes stand-in NavHosts to check what the host keeps.
    content: @Composable (tab: AppTab) -> Unit = { tab -> AppNavHost(tab = tab, tabs = tabs, appVersion = appVersion) },
) {
    val state by tabs.state.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()

    // A holder made afresh (a language switch: ProvideAppLanguage's key rebuilds this host) has dropped every tab's
    // stack but the selected one's, so their last reports no longer hold (MV-M8 round 1: after ar → en → ar, an Arabic
    // report would count again and the bar hide then re-show). Restored after an Activity recreation, the stacks are
    // all there and the reports stand.
    var restored by rememberSaveable { mutableStateOf(false) }
    val composedFirst = remember { tabs.selected }
    LaunchedEffect(Unit) {
        if (!restored) tabs.forgetStacks(except = composedFirst)
        restored = true
    }

    // Back on the root of any tab but Home goes to Home; on Home's root it leaves the app. Off a root the
    // tab's NavHost handles Back (its own handler is the enabled one there).
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.backGoesHome,
        onBackCompleted = { tabs.select(AppTab.Home) },
    )

    Scaffold(
        modifier = modifier,
        // Each screen handles its own top inset (some run full-bleed under the status bar).
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // Slides away with a pushed screen and back with its root (instant with reduced motion).
            AnimatedVisibility(
                visible = state.barVisible,
                enter = expandVertically(animationSpec = seeroTween(SeeroMotion.Medium)),
                exit = shrinkVertically(animationSpec = seeroTween(SeeroMotion.Medium)),
            ) {
                SeeroNavigationBar(
                    props =
                        SeeroNavigationBar.Props(
                            items =
                                AppTab.entries.map { tab ->
                                    SeeroNavigationBar.Item(
                                        label = stringResource(tab.title),
                                        icon = tab.icon,
                                        selected = tab == state.selected,
                                        testTag = tab.testTag,
                                        badgeCount = tab.badgeCount(upcomingTrips),
                                        badgeSpoken = tab.badgeSpoken,
                                    )
                                },
                            onSelect = { index -> tabs.onTabTapped(AppTab.entries[index]) },
                        ),
                )
            }
        },
    ) { scaffoldPadding ->
        // A pushed screen gets the whole window from its first frame (MV-M7): the bar slides away drawn over it instead
        // of shrinking the screen with it, which moved the screen's own sticky bar down and grew its list mid-transition.
        // Back on a root the bar's room is given back as it slides in, as before.
        val padding = if (state.barVisible) scaffoldPadding else NoPadding
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            holder.SaveableStateProvider(state.selected) { content(state.selected) }
            // On a root only: a pushed screen's own bottom bar (a trip's "Continue") stays clear.
            if (state.barVisible) banner(Modifier.align(Alignment.BottomCenter).padding(SeeroSpacing.lg))
        }
    }
    overlay()
}

private val NoPadding = PaddingValues()
