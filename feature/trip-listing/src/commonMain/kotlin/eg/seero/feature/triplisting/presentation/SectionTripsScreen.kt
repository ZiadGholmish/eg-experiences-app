package eg.seero.feature.triplisting.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.catalog.presentation.components.ListHeading
import eg.seero.core.catalog.presentation.components.ListTopBar
import eg.seero.core.catalog.presentation.components.headerCollapse
import eg.seero.core.catalog.presentation.components.listBody
import eg.seero.core.catalog.presentation.components.rememberListMotion
import eg.seero.core.catalog.presentation.components.rememberQueryStatus
import eg.seero.core.catalog.presentation.heartTap
import eg.seero.core.catalog.presentation.rememberThrottled
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.trip_per_person
import eg.seero.core.localization.generated.resources.trips_empty
import eg.seero.core.localization.generated.resources.trips_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * A Home row's "See all" (M4-M1b): the row's title and trip count, then every trip of the row, paged,
 * in the row's order. A section gone since Home was read is the error state (404), with its retry.
 * [sharedKey] is the Home row title that morphs into the heading on the way in (M4-M6).
 */
@Composable
internal fun SectionTripsScreen(
    sectionId: String,
    title: String?,
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    modifier: Modifier = Modifier,
    sharedKey: String? = null,
    onSignIn: () -> Unit = {},
    viewModel: SectionTripsViewModel = koinViewModel(key = "section:$sectionId") { parametersOf(sectionId, title) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A heart tapped by a guest opens the sign-in sheet (MP-M1).
    val onLike = remember(viewModel, onSignIn) { heartTap(viewModel::toggleLike, onSignIn) }
    val trips = viewModel.trips.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val perPersonLabel = stringResource(Res.string.trip_per_person)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SeeroSpacing.xl
    val status = trips.rememberQueryStatus()
    // One list, never switched: no chip order to slide from.
    val motion = rememberListMotion(status, switchKey = sectionId, order = 0)
    val appendRetry = rememberThrottled(trips::retry)

    val heading = state.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.trips_title)
    Column(modifier = modifier.fillMaxSize()) {
        // Collapsing header (2026-12-18): the list's title rises into the pinned bar as its heading scrolls up under it.
        ListTopBar(
            onBack = onBack,
            scrolled = { listState.canScrollBackward },
            title = heading,
            collapse = { listState.headerCollapse() },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).testTag(SECTION_LIST_TAG),
            contentPadding = PaddingValues(bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
        ) {
            item(key = KEY_HEADER, contentType = KEY_HEADER) {
                ListHeading(
                    label = heading,
                    totalItems = state.totalItems,
                    modifier = Modifier.padding(horizontal = SeeroSpacing.gutter).seeroSharedBounds(sharedKey),
                )
            }
            listBody(
                trips = trips,
                status = status,
                motion = motion,
                perPersonLabel = perPersonLabel,
                waitlistTags = state.waitlistTags,
                likes = state.likes,
                onLike = onLike,
                emptyMessage = { stringResource(Res.string.trips_empty) },
                onRetry = viewModel::retry,
                onAppendRetry = appendRetry,
                onTripClick = onTripClick,
            )
        }
    }
}

// Keys of the single items, each also its item's content type (one drawing each, M3-M11).
private const val KEY_HEADER = "header"

/** For tests: the section page's list. */
internal const val SECTION_LIST_TAG = "section_list"
