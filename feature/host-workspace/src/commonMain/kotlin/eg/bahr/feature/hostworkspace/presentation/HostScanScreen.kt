package eg.bahr.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.bahr.core.designsystem.components.BahrBottomSheet
import eg.bahr.core.designsystem.components.BahrFormField
import eg.bahr.core.designsystem.components.BahrPrimaryButton
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.action_retry
import eg.bahr.core.localization.generated.resources.host_cancel
import eg.bahr.core.localization.generated.resources.host_not_available_body
import eg.bahr.core.localization.generated.resources.host_scan_already
import eg.bahr.core.localization.generated.resources.host_scan_already_body
import eg.bahr.core.localization.generated.resources.host_scan_already_no_time
import eg.bahr.core.localization.generated.resources.host_scan_boarded
import eg.bahr.core.localization.generated.resources.host_scan_camera_allow
import eg.bahr.core.localization.generated.resources.host_scan_camera_blocked_body
import eg.bahr.core.localization.generated.resources.host_scan_camera_body
import eg.bahr.core.localization.generated.resources.host_scan_camera_denied_body
import eg.bahr.core.localization.generated.resources.host_scan_camera_denied_title
import eg.bahr.core.localization.generated.resources.host_scan_camera_title
import eg.bahr.core.localization.generated.resources.host_scan_checking
import eg.bahr.core.localization.generated.resources.host_scan_hint
import eg.bahr.core.localization.generated.resources.host_scan_next
import eg.bahr.core.localization.generated.resources.host_scan_no_answer
import eg.bahr.core.localization.generated.resources.host_scan_no_camera_body
import eg.bahr.core.localization.generated.resources.host_scan_no_camera_title
import eg.bahr.core.localization.generated.resources.host_scan_not_today
import eg.bahr.core.localization.generated.resources.host_scan_not_valid
import eg.bahr.core.localization.generated.resources.host_scan_not_valid_other
import eg.bahr.core.localization.generated.resources.host_scan_open_settings
import eg.bahr.core.localization.generated.resources.host_scan_ref_hint
import eg.bahr.core.localization.generated.resources.host_scan_ref_label
import eg.bahr.core.localization.generated.resources.host_scan_ref_missing
import eg.bahr.core.localization.generated.resources.host_scan_ref_rejected
import eg.bahr.core.localization.generated.resources.host_scan_ref_submit
import eg.bahr.core.localization.generated.resources.host_scan_ref_title
import eg.bahr.core.localization.generated.resources.host_scan_ref_too_long
import eg.bahr.core.localization.generated.resources.host_scan_revoked
import eg.bahr.core.localization.generated.resources.host_scan_title
import eg.bahr.core.localization.generated.resources.host_scan_too_many
import eg.bahr.core.localization.generated.resources.host_scan_too_many_unknown
import eg.bahr.core.localization.generated.resources.host_scan_torch_off
import eg.bahr.core.localization.generated.resources.host_scan_torch_on
import eg.bahr.core.localization.generated.resources.host_scan_type_ref
import eg.bahr.core.localization.generated.resources.host_scan_undo
import eg.bahr.core.localization.generated.resources.host_scan_undo_closed
import eg.bahr.core.localization.generated.resources.host_scan_undo_not_available
import eg.bahr.core.localization.generated.resources.host_scan_undone
import eg.bahr.core.localization.generated.resources.host_scan_undone_anon
import eg.bahr.core.localization.generated.resources.host_scan_unpaid
import eg.bahr.core.localization.generated.resources.host_scan_unreadable
import eg.bahr.core.localization.generated.resources.host_scan_who
import eg.bahr.core.localization.generated.resources.host_scan_wrong
import eg.bahr.core.localization.generated.resources.host_scan_wrong_body
import eg.bahr.core.localization.generated.resources.host_seats_count
import eg.bahr.core.localization.generated.resources.host_suspended_body
import eg.bahr.core.localization.localizedMessage
import eg.bahr.feature.hostworkspace.model.BoardedBookingDto
import eg.bahr.feature.hostworkspace.presentation.components.CameraAccess
import eg.bahr.feature.hostworkspace.presentation.components.HostTopBar
import eg.bahr.feature.hostworkspace.presentation.components.TicketCamera
import eg.bahr.feature.hostworkspace.presentation.components.cairoTime
import eg.bahr.feature.hostworkspace.presentation.components.rememberCameraPermission
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Scanning tickets on one of the host's dates (M5-M5; the handoff has no scanner, so the layout is this step's): the
 * top bar with the torch, the camera with a square to aim into, and under it "Type a booking reference". A result
 * rises from the bottom over the camera: green BOARDED with who and how many, amber ALREADY_BOARDED with the first
 * time, red for a ticket that does not board here; "Scan next" (the one coral action) goes back to the camera, and
 * "Undo boarding" takes a mistaken boarding back.
 *
 * The camera is asked for once on arrival; refused, the page says so and offers the system prompt again (Android,
 * first refusal) or Settings, and typing a reference works throughout.
 */
@Composable
internal fun HostScanScreen(
    departureId: String,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: HostScanViewModel = koinViewModel { parametersOf(departureId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    val permission = rememberCameraPermission()
    val access = permission.access
    // The host came here to scan: the system prompt shows at once, over the explanation of why.
    LaunchedEffect(access) { if (access == CameraAccess.NotAsked) permission.request() }
    var torchAvailable by remember { mutableStateOf(false) }
    // Both platforms open the camera dark again after the app comes back: the toggle follows (review #6).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.torchOff() }

    HostScanContent(
        state = state,
        access = access,
        torchAvailable = torchAvailable,
        actions =
            HostScanActions(
                onBack = onBack,
                onTorch = viewModel::toggleTorch,
                onAllowCamera = permission::request,
                onOpenSettings = permission::openSettings,
                onTypeRef = viewModel::openRef,
                onNext = viewModel::next,
                onRetry = viewModel::retry,
                onUndo = viewModel::undo,
            ),
        camera = { modifier ->
            TicketCamera(
                torchOn = state.torchOn,
                onCode = viewModel::onCode,
                onTorchAvailable = { available ->
                    torchAvailable = available
                    if (!available) viewModel.torchOff()
                },
                modifier = modifier,
            )
        },
    )
    state.ref?.let { form ->
        RefSheet(
            form = form,
            actions = RefActions(onText = viewModel::onRefText, onSubmit = viewModel::submitRef, onDismiss = viewModel::closeRef),
        )
    }
}

internal class HostScanActions(
    val onBack: () -> Unit = {},
    val onTorch: () -> Unit = {},
    val onAllowCamera: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onTypeRef: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onUndo: () -> Unit = {},
)

/**
 * Stateless, for the screenshot tests. [camera] is the live camera on a device and a plain ground in the tests
 * (Robolectric has no camera).
 */
@Composable
internal fun HostScanContent(
    state: HostScanUiState,
    access: CameraAccess,
    torchAvailable: Boolean,
    actions: HostScanActions,
    camera: @Composable (Modifier) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { HostTopBar(title = stringResource(Res.string.host_scan_title), onBack = actions.onBack) }
            if (access == CameraAccess.Granted && torchAvailable) {
                val on = state.torchOn
                IconButton(
                    onClick = actions.onTorch,
                    modifier = Modifier.padding(end = BahrSpacing.sm).size(BahrSize.touchTarget).testTag(SCAN_TORCH_TAG),
                ) {
                    Icon(
                        (if (on) BahrIcons.FlashlightOn else BahrIcons.FlashlightOff).outlined(),
                        contentDescription = stringResource(if (on) Res.string.host_scan_torch_off else Res.string.host_scan_torch_on),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(BahrSize.iconNav),
                    )
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (access == CameraAccess.Granted) {
                Viewfinder(camera, checking = state.phase == ScanPhase.Checking)
            } else if (state.phase == ScanPhase.Looking || state.phase == ScanPhase.Checking) {
                // A result (from a typed reference) takes the explanation's place, so it never covers its button (review #4).
                CameraOff(access, actions)
            }
            ResultPanel(state.phase, actions, Modifier.align(Alignment.BottomCenter))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = BahrSpacing.gutter, vertical = BahrSpacing.md),
        ) {
            HostOutlinedButton(
                text = stringResource(Res.string.host_scan_type_ref),
                onClick = actions.onTypeRef,
                leadingIcon = BahrIcons.Keyboard,
                enabled = !state.busy,
                modifier = Modifier.testTag(SCAN_TYPE_REF_TAG),
            )
        }
    }
}

/** The camera full width on the media ground, a square to aim into with the dim around it, and the hint under it. */
@Composable
private fun BoxScope.Viewfinder(
    camera: @Composable (Modifier) -> Unit,
    checking: Boolean,
) {
    val scrim = BahrTheme.colors.scrim
    val marks = BahrTheme.colors.onMediaGround
    val corner = BahrTheme.shapes.large.topStart
    Box(Modifier.matchParentSize().background(BahrTheme.colors.mediaGround)) { camera(Modifier.matchParentSize()) }
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics {}
            .drawWithCache {
                val side =
                    minOf(
                        BahrSize.scanFrame.toPx(),
                        size.width - BahrSpacing.xxl.toPx() * 2,
                        size.height - BahrSpacing.xxl.toPx() * 2,
                    )
                val frame = Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
                val radius = corner.toPx(frame.size, this)
                // The dim everywhere but the square: the window is cut out with even-odd filling.
                val dim =
                    Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(Offset.Zero, size))
                        addRoundRect(RoundRect(frame, CornerRadius(radius)))
                    }
                val stroke = BahrSize.scanFrameStroke.toPx()
                val arm = BahrSize.scanFrameCorner.toPx()
                onDrawBehind {
                    drawPath(dim, scrim)
                    // Four corner marks, each two arms from the corner.
                    listOf(
                        frame.topLeft to Offset(1f, 1f),
                        frame.topRight to Offset(-1f, 1f),
                        frame.bottomLeft to Offset(1f, -1f),
                        frame.bottomRight to Offset(-1f, -1f),
                    ).forEach { (point, toward) ->
                        drawLine(marks, point, point + Offset(arm * toward.x, 0f), stroke, StrokeCap.Round)
                        drawLine(marks, point, point + Offset(0f, arm * toward.y), stroke, StrokeCap.Round)
                    }
                }
            },
    )
    if (checking) {
        CircularProgressIndicator(
            color = BahrTheme.colors.onMediaGround,
            modifier = Modifier.align(Alignment.Center).size(BahrSize.touchTarget),
        )
    }
    Text(
        text = stringResource(if (checking) Res.string.host_scan_checking else Res.string.host_scan_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = BahrTheme.colors.onMediaGround,
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = BahrSpacing.xl, vertical = BahrSpacing.xl)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** No camera to show: not asked yet (the prompt is up), refused, refused for good, or none on the device. */
@Composable
private fun CameraOff(
    access: CameraAccess,
    actions: HostScanActions,
) {
    val (title, body) =
        when (access) {
            CameraAccess.NoCamera -> Res.string.host_scan_no_camera_title to Res.string.host_scan_no_camera_body
            CameraAccess.Denied -> Res.string.host_scan_camera_denied_title to Res.string.host_scan_camera_denied_body
            CameraAccess.Blocked -> Res.string.host_scan_camera_denied_title to Res.string.host_scan_camera_blocked_body
            else -> Res.string.host_scan_camera_title to Res.string.host_scan_camera_body
        }
    Column(
        modifier = Modifier.fillMaxSize().padding(BahrSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(BahrSize.stateDisc).clip(BahrTheme.shapes.full).background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                (if (access == CameraAccess.NotAsked) BahrIcons.QrCodeScanner else BahrIcons.NoPhotography).outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(BahrSize.iconState),
            )
        }
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = BahrTheme.colors.onSurfaceSecondary,
            textAlign = TextAlign.Center,
        )
        when (access) {
            CameraAccess.NotAsked, CameraAccess.Denied ->
                HostOutlinedButton(
                    stringResource(Res.string.host_scan_camera_allow),
                    actions.onAllowCamera,
                    Modifier.testTag(SCAN_ALLOW_TAG),
                )
            CameraAccess.Blocked ->
                HostOutlinedButton(
                    stringResource(Res.string.host_scan_open_settings),
                    actions.onOpenSettings,
                    Modifier.testTag(SCAN_SETTINGS_TAG),
                )
            else -> Unit
        }
    }
}

/** How a result panel looks: its tint, its icon and its words. */
private class PanelLook(
    val container: Color,
    val content: Color,
    val icon: ImageVector,
    val title: String,
    val lines: List<String>,
)

/**
 * The result over the bottom of the camera (a panel in the page rather than a modal sheet: the camera stays in view, and
 * nothing can swipe it away half read). Read out as soon as it shows.
 */
@Composable
private fun ResultPanel(
    phase: ScanPhase,
    actions: HostScanActions,
    modifier: Modifier = Modifier,
) {
    val look = panelLook(phase) ?: return
    val result = phase as? ScanPhase.Result
    // Only with someone to undo: a result without its booking (a server breaking the contract) has nothing to send.
    val canUndo =
        when (val outcome = result?.outcome) {
            is ScanOutcome.Boarded -> outcome.booking != null
            is ScanOutcome.AlreadyBoarded -> outcome.booking != null
            else -> false
        }
    val noAnswer = phase == ScanPhase.Failed(ScanProblem.NoAnswer)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(BahrTheme.shapes.sheet)
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = BahrSpacing.gutter, end = BahrSpacing.gutter, top = BahrSpacing.gutter, bottom = BahrSpacing.md)
                .testTag(SCAN_RESULT_TAG),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(BahrTheme.shapes.large)
                    .background(look.container)
                    .padding(BahrSpacing.lg)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
        ) {
            Icon(look.icon, contentDescription = null, tint = look.content, modifier = Modifier.size(BahrSize.iconSheet))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
                Text(
                    look.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = look.content,
                    modifier = Modifier.semantics { heading() },
                )
                look.lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = look.content) }
            }
        }
        result?.undoProblem?.let { problem ->
            Text(
                text = undoProblemText(problem),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(BahrTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(BahrSpacing.md)
                        .semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        if (noAnswer) {
            BahrPrimaryButton(
                text = stringResource(Res.string.action_retry),
                onClick = actions.onRetry,
                modifier = Modifier.fillMaxWidth().testTag(SCAN_RETRY_TAG),
            )
            HostOutlinedButton(stringResource(Res.string.host_scan_next), actions.onNext, Modifier.testTag(SCAN_NEXT_TAG))
        } else {
            BahrPrimaryButton(
                text = stringResource(Res.string.host_scan_next),
                onClick = actions.onNext,
                leadingIcon = BahrIcons.QrCodeScanner.outlined(),
                enabled = result?.undoing != true,
                modifier = Modifier.fillMaxWidth().testTag(SCAN_NEXT_TAG),
            )
        }
        if (canUndo) {
            TextButton(
                onClick = actions.onUndo,
                enabled = result?.undoing != true,
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag(SCAN_UNDO_TAG),
            ) {
                if (result?.undoing == true) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = BahrSize.connector,
                        modifier = Modifier.padding(end = BahrSpacing.sm).size(BahrSize.iconMedium),
                    )
                } else {
                    Icon(
                        BahrIcons.Undo.outlined(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = BahrSpacing.sm).size(BahrSize.iconMedium),
                    )
                }
                Text(
                    stringResource(Res.string.host_scan_undo),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun panelLook(phase: ScanPhase): PanelLook? {
    val scheme = MaterialTheme.colorScheme
    val colors = BahrTheme.colors
    // Resolved here: the builders below are plain lambdas, which may not load a resource themselves.
    val check = BahrIcons.CheckCircle.filled()
    val history = BahrIcons.History.outlined()
    val error = BahrIcons.Error.filled()
    val info = BahrIcons.Info.outlined()
    val green = { title: String, lines: List<String> -> PanelLook(colors.successContainer, colors.onSuccessContainer, check, title, lines) }
    val amber = {
        title: String,
        lines: List<String>,
        ->
        PanelLook(scheme.secondaryContainer, scheme.onSecondaryContainer, history, title, lines)
    }
    val red = { title: String, lines: List<String> -> PanelLook(scheme.errorContainer, scheme.onErrorContainer, error, title, lines) }
    val neutral = { title: String -> PanelLook(colors.surfaceLow, scheme.onSurface, info, title, emptyList()) }
    return when (phase) {
        ScanPhase.Looking, ScanPhase.Checking -> null
        is ScanPhase.Undone ->
            neutral(phase.name?.let { stringResource(Res.string.host_scan_undone, it) } ?: stringResource(Res.string.host_scan_undone_anon))
        is ScanPhase.Failed -> neutral(scanProblemText(phase.problem))
        is ScanPhase.Result ->
            when (val outcome = phase.outcome) {
                is ScanOutcome.Boarded -> green(stringResource(Res.string.host_scan_boarded), bookingLines(outcome.booking))
                is ScanOutcome.AlreadyBoarded ->
                    amber(
                        outcome.at?.let { stringResource(Res.string.host_scan_already, BahrFormat.ltr(cairoTime(it))) }
                            ?: stringResource(Res.string.host_scan_already_no_time),
                        bookingLines(outcome.booking) + stringResource(Res.string.host_scan_already_body),
                    )
                ScanOutcome.WrongDeparture ->
                    red(stringResource(Res.string.host_scan_wrong), listOf(stringResource(Res.string.host_scan_wrong_body)))
                is ScanOutcome.NotValid ->
                    red(
                        stringResource(Res.string.host_scan_not_valid),
                        listOf(
                            stringResource(
                                when (outcome.reason) {
                                    NotValidReason.Unreadable -> Res.string.host_scan_unreadable
                                    NotValidReason.Revoked -> Res.string.host_scan_revoked
                                    NotValidReason.NotToday -> Res.string.host_scan_not_today
                                    NotValidReason.Unknown -> Res.string.host_scan_not_valid_other
                                },
                            ),
                        ),
                    )
            }
    }
}

/**
 * The name on its own line (a name in the other script would scramble a mixed line), then "2 seats · BRL-…" (the
 * reference left to right), and a warning when the host has still to take the money.
 */
@Composable
private fun bookingLines(booking: BoardedBookingDto?): List<String> {
    booking ?: return emptyList()
    val seats = pluralStringResource(Res.plurals.host_seats_count, booking.partySize, booking.partySize)
    return listOfNotNull(
        booking.name,
        stringResource(Res.string.host_scan_who, seats, BahrFormat.ltr(booking.ref)),
        stringResource(Res.string.host_scan_unpaid).takeIf { !booking.paid },
    )
}

@Composable
private fun scanProblemText(problem: ScanProblem): String =
    when (problem) {
        ScanProblem.NoAnswer -> stringResource(Res.string.host_scan_no_answer)
        is ScanProblem.TooMany ->
            problem.at?.let { stringResource(Res.string.host_scan_too_many, BahrFormat.ltr(cairoTime(it))) }
                ?: stringResource(Res.string.host_scan_too_many_unknown)
        ScanProblem.NotAvailable -> stringResource(Res.string.host_not_available_body)
        ScanProblem.Suspended -> stringResource(Res.string.host_suspended_body)
        is ScanProblem.Other -> problem.error.localizedMessage()
    }

@Composable
private fun undoProblemText(problem: UndoProblem): String =
    when (problem) {
        UndoProblem.Closed -> stringResource(Res.string.host_scan_undo_closed)
        UndoProblem.NotAvailable -> stringResource(Res.string.host_scan_undo_not_available)
        is UndoProblem.Other -> problem.error.localizedMessage()
    }

internal class RefActions(
    val onText: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** Typing a booking reference: one field, left to right, in capitals; "Board" sends it as a scan. */
@Composable
internal fun RefSheet(
    form: RefForm,
    actions: RefActions,
    inSheet: Boolean = true,
) {
    val props =
        BahrBottomSheet.Props(
            title = stringResource(Res.string.host_scan_ref_title),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    BahrBottomSheet.Action(
                        stringResource(Res.string.host_scan_ref_submit),
                        onClick = actions.onSubmit,
                        testTag = SCAN_REF_SUBMIT_TAG,
                    ),
                ),
            cancel = BahrBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss),
        )
    HostSheet(inSheet, props) {
        BahrFormField(
            props =
                BahrFormField.Props(
                    label = stringResource(Res.string.host_scan_ref_label),
                    value = form.text,
                    onValueChange = actions.onText,
                    support = stringResource(Res.string.host_scan_ref_hint),
                    error =
                        form.problem?.let {
                            when (it) {
                                RefProblem.Missing -> stringResource(Res.string.host_scan_ref_missing)
                                RefProblem.TooLong -> stringResource(Res.string.host_scan_ref_too_long, HostScanViewModel.REF_MAX)
                                RefProblem.Rejected -> stringResource(Res.string.host_scan_ref_rejected)
                            }
                        },
                    leftToRight = true,
                    keyboard = BahrFormField.Keyboard.Code,
                    imeAction = ImeAction.Done,
                    onImeAction = actions.onSubmit,
                    testTag = SCAN_REF_FIELD_TAG,
                ),
        )
    }
}

internal const val SCAN_TORCH_TAG = "host_scan_torch"
internal const val SCAN_TYPE_REF_TAG = "host_scan_type_ref"
internal const val SCAN_ALLOW_TAG = "host_scan_allow"
internal const val SCAN_SETTINGS_TAG = "host_scan_settings"
internal const val SCAN_RESULT_TAG = "host_scan_result"
internal const val SCAN_NEXT_TAG = "host_scan_next"
internal const val SCAN_RETRY_TAG = "host_scan_retry"
internal const val SCAN_UNDO_TAG = "host_scan_undo"
internal const val SCAN_REF_FIELD_TAG = "host_scan_ref_field"
internal const val SCAN_REF_SUBMIT_TAG = "host_scan_ref_submit"
