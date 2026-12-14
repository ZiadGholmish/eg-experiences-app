package eg.bahr.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.bahr.core.common.locale.AppLanguage
import eg.bahr.core.designsystem.components.BahrBadge
import eg.bahr.core.designsystem.components.BahrEmptyView
import eg.bahr.core.designsystem.components.BahrErrorView
import eg.bahr.core.designsystem.components.BahrLoadingView
import eg.bahr.core.designsystem.components.BahrNoConnectionView
import eg.bahr.core.designsystem.components.BahrPrimaryButton
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.lifecycle.RefreshesOnReturn
import eg.bahr.core.designsystem.theme.BahrElevation
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.bahrShadow
import eg.bahr.core.localization.currentAppLanguage
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.action_retry
import eg.bahr.core.localization.generated.resources.host_boarded_count
import eg.bahr.core.localization.generated.resources.host_broadcast_cta
import eg.bahr.core.localization.generated.resources.host_broadcast_last
import eg.bahr.core.localization.generated.resources.host_broadcast_next_at
import eg.bahr.core.localization.generated.resources.host_broadcast_nobody
import eg.bahr.core.localization.generated.resources.host_broadcast_note
import eg.bahr.core.localization.generated.resources.host_broadcast_reached
import eg.bahr.core.localization.generated.resources.host_broadcast_sent
import eg.bahr.core.localization.generated.resources.host_closed_cancelled
import eg.bahr.core.localization.generated.resources.host_closed_completed
import eg.bahr.core.localization.generated.resources.host_collected
import eg.bahr.core.localization.generated.resources.host_dismiss
import eg.bahr.core.localization.generated.resources.host_group_removed_notice
import eg.bahr.core.localization.generated.resources.host_group_replaced_notice
import eg.bahr.core.localization.generated.resources.host_group_saved_notice
import eg.bahr.core.localization.generated.resources.host_group_sent_notice
import eg.bahr.core.localization.generated.resources.host_legend
import eg.bahr.core.localization.generated.resources.host_legend_held
import eg.bahr.core.localization.generated.resources.host_list_empty
import eg.bahr.core.localization.generated.resources.host_list_note
import eg.bahr.core.localization.generated.resources.host_list_title
import eg.bahr.core.localization.generated.resources.host_manual_added
import eg.bahr.core.localization.generated.resources.host_manual_check_notice
import eg.bahr.core.localization.generated.resources.host_manual_open
import eg.bahr.core.localization.generated.resources.host_mark_paid_done
import eg.bahr.core.localization.generated.resources.host_mode_subtitle
import eg.bahr.core.localization.generated.resources.host_money_commission
import eg.bahr.core.localization.generated.resources.host_money_gross
import eg.bahr.core.localization.generated.resources.host_money_negative
import eg.bahr.core.localization.generated.resources.host_money_note
import eg.bahr.core.localization.generated.resources.host_money_refunds
import eg.bahr.core.localization.generated.resources.host_money_share
import eg.bahr.core.localization.generated.resources.host_money_title
import eg.bahr.core.localization.generated.resources.host_not_available_body
import eg.bahr.core.localization.generated.resources.host_not_available_title
import eg.bahr.core.localization.generated.resources.host_privacy
import eg.bahr.core.localization.generated.resources.host_scan_open
import eg.bahr.core.localization.generated.resources.host_seats_booked
import eg.bahr.core.localization.generated.resources.host_seats_capacity
import eg.bahr.core.localization.generated.resources.host_suspended_body
import eg.bahr.core.localization.generated.resources.host_suspended_title
import eg.bahr.core.localization.generated.resources.host_trip_line
import eg.bahr.core.localization.generated.resources.host_trip_line_return
import eg.bahr.core.localization.isOffline
import eg.bahr.core.localization.isRetryable
import eg.bahr.core.localization.localizedMessage
import eg.bahr.feature.hostworkspace.model.HostDepartureDto
import eg.bahr.feature.hostworkspace.model.HostDepartureStatus
import eg.bahr.feature.hostworkspace.model.HostEarningsFiguresDto
import eg.bahr.feature.hostworkspace.model.HostMoneyDto
import eg.bahr.feature.hostworkspace.model.HostTravellerDto
import eg.bahr.feature.hostworkspace.presentation.components.AVATAR_TONES
import eg.bahr.feature.hostworkspace.presentation.components.GroupLinkCard
import eg.bahr.feature.hostworkspace.presentation.components.GroupLinkCardActions
import eg.bahr.feature.hostworkspace.presentation.components.HostTopBar
import eg.bahr.feature.hostworkspace.presentation.components.PickupHeader
import eg.bahr.feature.hostworkspace.presentation.components.SeatBar
import eg.bahr.feature.hostworkspace.presentation.components.StatTile
import eg.bahr.feature.hostworkspace.presentation.components.TravellerRow
import eg.bahr.feature.hostworkspace.presentation.components.cairoMoment
import eg.bahr.feature.hostworkspace.presentation.components.cairoTime
import eg.bahr.feature.hostworkspace.presentation.components.pickupGroups
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant

/**
 * One of the host's dates (M5-M1, handoff §7 "Host's trip view"): the date and trip, the two stat tiles, the seat bar,
 * who is on the bus (newest first), and the sticky coral "Message all N bookings" with a quiet "Add a booking" under
 * it while the date is open, beside "Scan tickets" (M5-M5: [onScan] opens the scanner). [onSignedOut]: host mode's sign-in ended while this page was open (back to its sign-in).
 */
@Composable
internal fun HostDepartureScreen(
    departureId: String,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onScan: () -> Unit,
    viewModel: HostDepartureViewModel = koinViewModel { parametersOf(departureId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    RefreshesOnReturn(viewModel::reload)
    val language = currentAppLanguage
    // Resolved once here, not in every row (Compose performance: CompositionLocals out of lazy items).
    val uriHandler = LocalUriHandler.current
    val call = remember(uriHandler) { { phone: String -> runCatching { uriHandler.openUri("tel:$phone") } } }

    HostDepartureContent(
        state = state,
        actions =
            HostDepartureActions(
                onBack = onBack,
                onRetry = viewModel::reload,
                onScan = onScan,
                onCall = { call(it) },
                onBroadcast = viewModel::openBroadcast,
                onManual = { viewModel.openManualBooking(language.tag) },
                onMarkPaid = viewModel::openMarkPaid,
                onDismissNotice = viewModel::dismissNotice,
                group =
                    GroupLinkCardActions(
                        onAdd = viewModel::openGroupLink,
                        onRemove = viewModel::openRemoveGroupLink,
                        onSend = viewModel::sendGroupLink,
                        onDismissProblem = viewModel::dismissGroupLinkProblem,
                    ),
            ),
    )
    val departure = state.departure
    val sheetPickups =
        remember(departure?.pickups, departure?.date) {
            // The sheets offer only live pickups: one taken off the trip is listed for the bookings still naming it, and
            // naming it in a broadcast or a booking would be PICKUP_UNKNOWN. The manifest still groups under it.
            SheetPickups(
                departure?.pickups.orEmpty().filter { it.pickup.removed != true },
                departure?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            )
        }
    state.broadcast?.let { form ->
        BroadcastSheet(
            form = form,
            dayLabel = departure?.dayLabel.orEmpty(),
            bookings = departure?.bookings?.size ?: 0,
            pickups = sheetPickups,
            actions =
                BroadcastActions(
                    onMessage = viewModel::onBroadcastMessage,
                    onPickup = viewModel::onBroadcastPickup,
                    onReview = viewModel::reviewBroadcast,
                    onEdit = viewModel::editBroadcast,
                    onSend = viewModel::sendBroadcast,
                    onDismiss = viewModel::closeBroadcast,
                ),
        )
    }
    state.manual?.let { form ->
        ManualBookingSheet(
            form = form,
            dayLabel = departure?.dayLabel.orEmpty(),
            pickups = sheetPickups,
            actions =
                ManualActions(
                    onName = viewModel::onManualName,
                    onPhone = viewModel::onManualPhone,
                    onParty = viewModel::onManualParty,
                    onPaid = viewModel::onManualPaid,
                    onLocale = viewModel::onManualLocale,
                    onNote = viewModel::onManualNote,
                    onPickup = viewModel::onManualPickup,
                    onReview = viewModel::reviewManual,
                    onEdit = viewModel::editManual,
                    onAdd = viewModel::addManualBooking,
                    onDismiss = viewModel::closeManual,
                ),
        )
    }
    state.markPaid?.let { form ->
        MarkPaidSheet(form = form, actions = MarkPaidActions(onConfirm = viewModel::confirmMarkPaid, onDismiss = viewModel::closeMarkPaid))
    }
    state.groupLink.editor?.let { editor ->
        GroupLinkEditorSheet(
            editor = editor,
            actions =
                GroupLinkEditorActions(
                    onInput = viewModel::onGroupLinkInput,
                    onPasted = viewModel::onGroupLinkPasted,
                    onSave = viewModel::saveGroupLink,
                    onDismiss = viewModel::closeGroupLink,
                ),
        )
    }
    state.groupLink.removal?.let { removal ->
        GroupLinkRemovalSheet(
            removal = removal,
            actions = GroupLinkRemovalActions(onConfirm = viewModel::confirmRemoveGroupLink, onDismiss = viewModel::closeRemoveGroupLink),
        )
    }
}

internal class HostDepartureActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCall: (String) -> Unit = {},
    val onBroadcast: () -> Unit = {},
    val onManual: () -> Unit = {},
    val onScan: () -> Unit = {},
    val onMarkPaid: (HostTravellerDto) -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    /** MW2-M1: the WhatsApp group card's buttons. */
    val group: GroupLinkCardActions = GroupLinkCardActions(),
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun HostDepartureContent(
    state: HostDepartureUiState,
    actions: HostDepartureActions,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        // The page's own heading carries the date and trip (handoff §7); the bar only names host mode's view.
        HostTopBar(title = stringResource(Res.string.host_mode_subtitle), onBack = actions.onBack)
        when (val load = state.load) {
            ManifestLoad.Loading -> BahrLoadingView(Modifier.weight(1f))
            ManifestLoad.NotAvailable ->
                Message(
                    stringResource(Res.string.host_not_available_title),
                    stringResource(Res.string.host_not_available_body),
                    Modifier.weight(1f),
                )
            ManifestLoad.Suspended ->
                Message(
                    stringResource(Res.string.host_suspended_title),
                    stringResource(Res.string.host_suspended_body),
                    Modifier.weight(1f),
                )
            // M6-M4: the manifest could not be read for want of a network.
            is ManifestLoad.Failed if load.error.isOffline ->
                BahrNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
            is ManifestLoad.Failed ->
                BahrErrorView(
                    message = load.error.localizedMessage(),
                    retryLabel = stringResource(Res.string.action_retry),
                    onRetry = if (load.error.isRetryable) actions.onRetry else null,
                    modifier = Modifier.weight(1f),
                )
            is ManifestLoad.Loaded -> {
                Manifest(load.departure, state, actions, Modifier.weight(1f))
                BottomActions(load.departure, state, actions)
            }
        }
    }
}

@Composable
private fun Manifest(
    departure: HostDepartureDto,
    state: HostDepartureUiState,
    actions: HostDepartureActions,
    modifier: Modifier = Modifier,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    val canMarkPaid = state.open
    val groups = remember(departure) { departure.pickupGroups() }
    val date = remember(departure.date) { runCatching { LocalDate.parse(departure.date) }.getOrNull() }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = BahrSpacing.gutter, end = BahrSpacing.gutter, bottom = BahrSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        item(key = KEY_HEADER, contentType = KEY_HEADER) { Header(departure) }
        state.notice?.let { notice ->
            item(key = KEY_NOTICE, contentType = KEY_NOTICE) { Notice(notice, actions.onDismissNotice) }
        }
        item(key = KEY_STATS, contentType = KEY_STATS) {
            Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
                StatTile(
                    icon = BahrIcons.Groups,
                    label = stringResource(Res.string.host_seats_booked),
                    figure = departure.seatsBooked.toString(),
                    after = stringResource(Res.string.host_seats_capacity, departure.capacity),
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    icon = BahrIcons.Payments,
                    label = stringResource(Res.string.host_collected),
                    // Formatted only: the server added it up (rule 7).
                    figure = money(departure.collected, arabic),
                    after = null,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // M6-B11: the date's money from Bahr's books (an older server sends none, and the row stays away).
        departure.money?.let { money ->
            item(key = KEY_MONEY, contentType = KEY_MONEY) { MoneyRow(money, arabic) }
        }
        item(key = KEY_SEATS, contentType = KEY_SEATS) {
            // A display hint (rule 3): the seats free now are the server's to decide when a booking is entered.
            val free = (departure.capacity - departure.seatsBooked - departure.seatsHeld).coerceAtLeast(0)
            val legend =
                if (departure.seatsHeld > 0) {
                    stringResource(Res.string.host_legend_held, departure.seatsBooked, departure.seatsHeld, free)
                } else {
                    stringResource(Res.string.host_legend, departure.seatsBooked, free)
                }
            Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
                SeatBar(booked = departure.seatsBooked, held = departure.seatsHeld, capacity = departure.capacity, description = legend)
                Text(legend, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        // MW2-M1: the date's WhatsApp group, above who is on the bus (a closed date without a link has nothing to show).
        if (departure.status == HostDepartureStatus.OPEN || departure.groupLink != null) {
            item(key = KEY_GROUP, contentType = KEY_GROUP) { GroupLinkCard(departure, state.groupLink, actions.group) }
        }
        item(key = KEY_LIST_HEADER, contentType = KEY_LIST_HEADER) {
            Column(Modifier.padding(top = BahrSpacing.sm), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.host_list_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Text(
                        stringResource(Res.string.host_list_note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BoardedCount(departure)
                Text(
                    stringResource(Res.string.host_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (departure.bookings.isEmpty()) {
            item(key = KEY_EMPTY, contentType = KEY_EMPTY) {
                BahrEmptyView(message = stringResource(Res.string.host_list_empty), modifier = Modifier.padding(vertical = BahrSpacing.xl))
            }
        }
        if (groups == null) {
            travellers(departure.bookings, canMarkPaid, actions)
        } else {
            // MK-M1: who boards where, stop by stop in route order, each under its time and the server's counts.
            groups.forEach { group ->
                val pickupId = group.pickup.pickup.id
                item(key = "$KEY_PICKUP:$pickupId", contentType = KEY_PICKUP) {
                    PickupHeader(group.pickup, date)
                }
                travellers(group.travellers, canMarkPaid, actions)
            }
        }
    }
}

/** The bookings of [list] as manifest rows, keyed by reference. */
private fun LazyListScope.travellers(
    list: List<HostTravellerDto>,
    canMarkPaid: Boolean,
    actions: HostDepartureActions,
) {
    itemsIndexed(list, key = { _, booking -> booking.ref }, contentType = { _, _ -> KEY_TRAVELLER }) { index, traveller ->
        TravellerRow(
            traveller = traveller,
            tone = AVATAR_TONES[index % AVATAR_TONES.size],
            canMarkPaid = canMarkPaid && traveller.manual && !traveller.paid && traveller.id != null,
            onCall = actions.onCall,
            onMarkPaid = { actions.onMarkPaid(traveller) },
        )
    }
}

/**
 * The date's money (M6-M2), as the ledger has it: what guests paid in the app, Bahr's commission, and the host's part
 * after commission and refunds (below zero on a date with only cash bookings, whose commission the host owes). Unlike
 * "Collected" above, cash the host took is not in the first figure; the note says so. Formatted only (rule 6).
 */
@Composable
private fun MoneyRow(
    money: HostEarningsFiguresDto,
    arabic: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BahrTheme.shapes.large)
                .background(BahrTheme.colors.surfaceLow)
                .padding(BahrSpacing.lg)
                .testTag(MONEY_ROW_TAG),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm),
    ) {
        Text(
            stringResource(Res.string.host_money_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        // Two by two, as the share's label names all three parts before it (gross − commission − refunds, the server's).
        Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
            MoneyFigure(stringResource(Res.string.host_money_gross), money.gross, arabic, Modifier.weight(1f))
            MoneyFigure(stringResource(Res.string.host_money_commission), money.commission, arabic, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
            MoneyFigure(stringResource(Res.string.host_money_refunds), money.refunds, arabic, Modifier.weight(1f))
            money.hostShare?.let {
                MoneyFigure(
                    stringResource(Res.string.host_money_share),
                    it,
                    arabic,
                    Modifier.weight(1f),
                    emphasis = true,
                )
            }
                ?: Spacer(Modifier.weight(1f))
        }
        // M6-B11: a date with cash bookings alone leaves the host's part below zero; say what that means (as the web).
        if (money.hostShare?.negative == true) {
            Text(
                stringResource(Res.string.host_money_negative),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(MONEY_NEGATIVE_TAG),
            )
        }
        Text(
            stringResource(Res.string.host_money_note),
            style = MaterialTheme.typography.bodySmall,
            color = BahrTheme.colors.onSurfaceSecondary,
        )
    }
}

@Composable
private fun MoneyFigure(
    label: String,
    amount: HostMoneyDto,
    arabic: Boolean,
    modifier: Modifier = Modifier,
    emphasis: Boolean = false,
) {
    // One reading per figure: its label, then the amount.
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            money(amount, arabic),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (emphasis) FontWeight.Bold else null,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.spokenMoney(amount, arabic),
        )
    }
}

@Composable
private fun Header(departure: HostDepartureDto) {
    Column(Modifier.padding(top = BahrSpacing.xs), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
        statusBadge(departure.status)?.let { BahrBadge(props = it) }
        Text(
            text = departure.dayLabel,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        val times = departure.trip
        Text(
            text =
                times.returnTime?.let {
                    stringResource(Res.string.host_trip_line_return, times.title, BahrFormat.ltr(times.departTime), BahrFormat.ltr(it))
                } ?: stringResource(Res.string.host_trip_line, times.title, BahrFormat.ltr(times.departTime)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Notice(
    notice: ManifestNotice,
    onDismiss: () -> Unit,
) {
    val warning = notice == ManifestNotice.CheckList || (notice as? ManifestNotice.GroupLinkSaved)?.replaced == true
    val text =
        when (notice) {
            ManifestNotice.CheckList -> stringResource(Res.string.host_manual_check_notice)
            is ManifestNotice.BookingAdded -> stringResource(Res.string.host_manual_added, notice.name)
            is ManifestNotice.MarkedPaid -> stringResource(Res.string.host_mark_paid_done, notice.name)
            is ManifestNotice.GroupLinkSaved ->
                stringResource(if (notice.replaced) Res.string.host_group_replaced_notice else Res.string.host_group_saved_notice)
            ManifestNotice.GroupLinkRemoved -> stringResource(Res.string.host_group_removed_notice)
            is ManifestNotice.GroupLinkSent ->
                stringResource(Res.string.host_group_sent_notice, notice.sentTo, notice.alreadySent, notice.unreachable)
            is ManifestNotice.BroadcastSent ->
                notice.nextAllowedAt?.let {
                    stringResource(Res.string.host_broadcast_sent, notice.recipients, BahrFormat.ltr(cairoTime(it)))
                } ?: pluralStringResource(Res.plurals.host_broadcast_reached, notice.recipients, notice.recipients)
        }
    val container = if (warning) MaterialTheme.colorScheme.secondaryContainer else BahrTheme.colors.successContainer
    val content = if (warning) MaterialTheme.colorScheme.onSecondaryContainer else BahrTheme.colors.onSuccessContainer
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BahrTheme.shapes.large)
                .background(container)
                .padding(start = BahrSpacing.md, top = BahrSpacing.xs, bottom = BahrSpacing.xs)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(NOTICE_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.sm),
    ) {
        Icon(
            (if (warning) BahrIcons.Info else BahrIcons.CheckCircle).outlined(),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(BahrSize.iconMedium),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = content, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(BahrSize.touchTarget)) {
            Icon(
                BahrIcons.Close.outlined(),
                contentDescription = stringResource(Res.string.host_dismiss),
                tint = content,
                modifier = Modifier.size(BahrSize.iconMedium),
            )
        }
    }
}

/**
 * The sticky foot (handoff §7): on an open date the coral broadcast and its note, then "Add a booking" outlined (coral
 * is for the one primary action); on a called-off or completed date only why nothing more can be done.
 */
@Composable
private fun BottomActions(
    departure: HostDepartureDto,
    state: HostDepartureUiState,
    actions: HostDepartureActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bahrShadow(BahrElevation.Sticky, RectangleShape, BahrTheme.colors)
                .background(BahrTheme.colors.surfaceTranslucent)
                .navigationBarsPadding()
                .padding(horizontal = BahrSpacing.gutter, vertical = BahrSpacing.md),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm),
    ) {
        if (departure.status != HostDepartureStatus.OPEN) {
            Text(
                text =
                    stringResource(
                        if (departure.status ==
                            HostDepartureStatus.CANCELLED
                        ) {
                            Res.string.host_closed_cancelled
                        } else {
                            Res.string.host_closed_completed
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            return@Column
        }
        val count = departure.bookings.size
        val locked = state.broadcastLockedUntil
        BahrPrimaryButton(
            text = pluralStringResource(Res.plurals.host_broadcast_cta, count, count),
            onClick = actions.onBroadcast,
            leadingIcon = BahrIcons.Campaign.outlined(),
            enabled = count > 0 && locked == null,
            modifier = Modifier.fillMaxWidth().testTag(BROADCAST_CTA_TAG),
        )
        Text(
            text = broadcastNote(departure, count, locked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Scanning (M5-M5) beside adding a booking: both quiet, so coral stays the broadcast's (one primary action).
        Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
            HostOutlinedButton(
                text = stringResource(Res.string.host_scan_open),
                onClick = actions.onScan,
                leadingIcon = BahrIcons.QrCodeScanner,
                modifier = Modifier.weight(1f).testTag(SCAN_OPEN_TAG),
            )
            HostOutlinedButton(
                stringResource(Res.string.host_manual_open),
                actions.onManual,
                Modifier.weight(1f).testTag(MANUAL_OPEN_TAG),
            )
        }
    }
}

@Composable
private fun broadcastNote(
    departure: HostDepartureDto,
    count: Int,
    locked: Instant?,
): String {
    val last = departure.broadcast?.let { parseInstant(it.lastSentAt) }
    return when {
        count == 0 -> stringResource(Res.string.host_broadcast_nobody)
        locked != null -> stringResource(Res.string.host_broadcast_next_at, BahrFormat.ltr(cairoTime(locked)))
        last != null -> stringResource(Res.string.host_broadcast_last, cairoMoment(last))
        else -> stringResource(Res.string.host_broadcast_note)
    }
}

/**
 * How many are on board (M5-M5): the server's seat counts (`seatsBoarded` of `seatsBooked`), never counted on the
 * device. Left out when nobody is booked, and by a server before M5-B6 (no count sent).
 */
@Composable
private fun BoardedCount(departure: HostDepartureDto) {
    val boarded = departure.seatsBoarded ?: return
    if (departure.seatsBooked <= 0) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Icon(
            BahrIcons.CheckCircle.filled(),
            contentDescription = null,
            tint = BahrTheme.colors.success,
            modifier = Modifier.size(BahrSize.iconMedium),
        )
        Text(
            text = stringResource(Res.string.host_boarded_count, boarded, departure.seatsBooked),
            style = MaterialTheme.typography.labelLarge,
            color = BahrTheme.colors.onSuccessContainer,
            modifier = Modifier.testTag(BOARDED_COUNT_TAG),
        )
    }
}

/** Not available, or suspended: a title and a line, the top bar's back the way out. */
@Composable
private fun Message(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(BahrSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            BahrIcons.EventBusy.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(BahrSize.iconState),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(body, style = MaterialTheme.typography.bodyLarge, color = BahrTheme.colors.onSurfaceSecondary, textAlign = TextAlign.Center)
    }
}

internal const val BROADCAST_CTA_TAG = "host_broadcast_cta"
internal const val MANUAL_OPEN_TAG = "host_manual_open"
internal const val NOTICE_TAG = "host_notice"
internal const val SCAN_OPEN_TAG = "host_scan_open"
internal const val BOARDED_COUNT_TAG = "host_boarded_count"
internal const val MONEY_ROW_TAG = "host_money_row"
internal const val MONEY_NEGATIVE_TAG = "host_money_negative"
private const val KEY_HEADER = "header"
private const val KEY_NOTICE = "notice"
private const val KEY_STATS = "stats"
private const val KEY_MONEY = "money"
private const val KEY_SEATS = "seats"
private const val KEY_LIST_HEADER = "list_header"
private const val KEY_GROUP = "group_link"
private const val KEY_EMPTY = "empty"
private const val KEY_TRAVELLER = "traveller"
private const val KEY_PICKUP = "pickup"
