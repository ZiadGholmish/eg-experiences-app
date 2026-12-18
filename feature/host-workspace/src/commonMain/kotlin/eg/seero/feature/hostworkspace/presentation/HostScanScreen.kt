package eg.seero.feature.hostworkspace.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.boarding.NotValidReason
import eg.seero.core.boarding.RefForm
import eg.seero.core.boarding.RefProblem
import eg.seero.core.boarding.ScanOutcome
import eg.seero.core.boarding.ScanPhase
import eg.seero.core.boarding.ScanProblem
import eg.seero.core.boarding.UndoProblem
import eg.seero.core.designsystem.components.TicketRefSheet
import eg.seero.core.designsystem.components.TicketScanner
import eg.seero.core.designsystem.components.TicketScannerContent
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.platform.CameraAccess
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.host_not_available_body
import eg.seero.core.localization.generated.resources.host_scan_already
import eg.seero.core.localization.generated.resources.host_scan_already_body
import eg.seero.core.localization.generated.resources.host_scan_already_no_time
import eg.seero.core.localization.generated.resources.host_scan_boarded
import eg.seero.core.localization.generated.resources.host_scan_no_answer
import eg.seero.core.localization.generated.resources.host_scan_not_today
import eg.seero.core.localization.generated.resources.host_scan_not_valid
import eg.seero.core.localization.generated.resources.host_scan_not_valid_other
import eg.seero.core.localization.generated.resources.host_scan_ref_missing
import eg.seero.core.localization.generated.resources.host_scan_ref_rejected
import eg.seero.core.localization.generated.resources.host_scan_ref_too_long
import eg.seero.core.localization.generated.resources.host_scan_revoked
import eg.seero.core.localization.generated.resources.host_scan_title
import eg.seero.core.localization.generated.resources.host_scan_too_many
import eg.seero.core.localization.generated.resources.host_scan_too_many_unknown
import eg.seero.core.localization.generated.resources.host_scan_undo_closed
import eg.seero.core.localization.generated.resources.host_scan_undo_not_available
import eg.seero.core.localization.generated.resources.host_scan_undone
import eg.seero.core.localization.generated.resources.host_scan_undone_anon
import eg.seero.core.localization.generated.resources.host_scan_unpaid
import eg.seero.core.localization.generated.resources.host_scan_unreadable
import eg.seero.core.localization.generated.resources.host_scan_who
import eg.seero.core.localization.generated.resources.host_scan_wrong
import eg.seero.core.localization.generated.resources.host_scan_wrong_body
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.core.localization.generated.resources.host_suspended_body
import eg.seero.core.localization.generated.resources.scan_boards_at
import eg.seero.core.localization.generated.resources.scan_moved_to
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.hostworkspace.model.BoardedBookingDto
import eg.seero.feature.hostworkspace.presentation.components.cairoTime
import eg.seero.feature.hostworkspace.presentation.components.pickupLine
import kotlinx.datetime.LocalDate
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
    // The camera, its permission and the torch's lifecycle are core:designsystem's TicketScanner (shared with guide
    // mode since MG-M2); what a scan means stays here.
    TicketScanner(
        props =
            scannerProps(
                state,
                HostScanActions(
                    onBack = onBack,
                    onTorch = viewModel::toggleTorch,
                    onTypeRef = viewModel::openRef,
                    onNext = viewModel::next,
                    onRetry = viewModel::retry,
                    onUndo = viewModel::undo,
                ),
            ),
        onCode = viewModel::onCode,
        onTorchOff = viewModel::torchOff,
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
    TicketScannerContent(
        props = scannerProps(state, actions),
        access = access,
        torchAvailable = torchAvailable,
        camera = camera,
        onAllowCamera = actions.onAllowCamera,
        onOpenSettings = actions.onOpenSettings,
    )
}

@Composable
private fun scannerProps(
    state: HostScanUiState,
    actions: HostScanActions,
) = TicketScanner.Props(
    title = stringResource(Res.string.host_scan_title),
    torchOn = state.torchOn,
    checking = state.phase == ScanPhase.Checking,
    busy = state.busy,
    panel = scanPanel(state.phase),
    onBack = actions.onBack,
    onTorch = actions.onTorch,
    onTypeRef = actions.onTypeRef,
    onNext = actions.onNext,
    onRetry = actions.onRetry,
    onUndo = actions.onUndo,
)

/** The result panel of [phase] in the host's words; null while the camera is looking. */
@Composable
private fun scanPanel(phase: ScanPhase<BoardedBookingDto>): TicketScanner.Panel? {
    val result = phase as? ScanPhase.Result
    // Only with someone to undo: a result without its booking (a server breaking the contract) has nothing to send.
    val canUndo =
        when (val outcome = result?.outcome) {
            is ScanOutcome.Boarded -> outcome.booking != null
            is ScanOutcome.AlreadyBoarded -> outcome.booking != null
            else -> false
        }
    val notice = result?.undoProblem?.let { undoProblemText(it) }

    fun panel(
        tone: TicketScanner.Tone,
        title: String,
        lines: List<String> = emptyList(),
    ) = TicketScanner.Panel(
        tone = tone,
        title = title,
        lines = lines,
        notice = notice,
        retry = phase == ScanPhase.Failed(ScanProblem.NoAnswer),
        canUndo = canUndo,
        undoing = result?.undoing == true,
    )
    return when (phase) {
        ScanPhase.Looking, ScanPhase.Checking -> null
        is ScanPhase.Undone ->
            panel(
                TicketScanner.Tone.Neutral,
                phase.name?.let { stringResource(Res.string.host_scan_undone, it) } ?: stringResource(Res.string.host_scan_undone_anon),
            )
        is ScanPhase.Failed -> panel(TicketScanner.Tone.Neutral, scanProblemText(phase.problem))
        is ScanPhase.Result ->
            when (val outcome = phase.outcome) {
                is ScanOutcome.Boarded ->
                    panel(TicketScanner.Tone.Success, stringResource(Res.string.host_scan_boarded), bookingLines(outcome.booking))
                is ScanOutcome.AlreadyBoarded ->
                    panel(
                        TicketScanner.Tone.Warning,
                        outcome.at?.let { stringResource(Res.string.host_scan_already, SeeroFormat.ltr(cairoTime(it))) }
                            ?: stringResource(Res.string.host_scan_already_no_time),
                        bookingLines(outcome.booking) + stringResource(Res.string.host_scan_already_body),
                    )
                ScanOutcome.WrongDeparture ->
                    panel(
                        TicketScanner.Tone.Error,
                        stringResource(Res.string.host_scan_wrong),
                        listOf(stringResource(Res.string.host_scan_wrong_body)),
                    )
                is ScanOutcome.NotValid ->
                    panel(
                        TicketScanner.Tone.Error,
                        stringResource(Res.string.host_scan_not_valid),
                        listOf(
                            // MR-B1: a code made before its booking moved says where it went.
                            outcome.movedTo?.let { stringResource(Res.string.scan_moved_to, SeeroFormat.date(it)) }
                                ?: stringResource(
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
 * reference left to right), where it boards (MK-M1), and a warning when the host has still to take the money.
 */
@Composable
private fun bookingLines(booking: BoardedBookingDto?): List<String> {
    booking ?: return emptyList()
    val seats = pluralStringResource(Res.plurals.host_seats_count, booking.partySize, booking.partySize)
    return listOfNotNull(
        booking.name,
        stringResource(Res.string.host_scan_who, seats, SeeroFormat.ltr(booking.ref)),
        // MK-M1: where this party boards, so one at the wrong stop shows.
        booking.pickup?.let { pickup ->
            stringResource(Res.string.scan_boards_at, pickupLine(pickup, runCatching { LocalDate.parse(booking.date) }.getOrNull()))
        },
        stringResource(Res.string.host_scan_unpaid).takeIf { !booking.paid },
    )
}

@Composable
private fun scanProblemText(problem: ScanProblem): String =
    when (problem) {
        ScanProblem.NoAnswer -> stringResource(Res.string.host_scan_no_answer)
        is ScanProblem.TooMany ->
            problem.at?.let { stringResource(Res.string.host_scan_too_many, SeeroFormat.ltr(cairoTime(it))) }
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

/** Typing a booking reference (core:designsystem's sheet); the words for what is wrong with it are the host's. */
@Composable
internal fun RefSheet(
    form: RefForm,
    actions: RefActions,
    inSheet: Boolean = true,
) {
    TicketRefSheet(
        props =
            TicketScanner.RefProps(
                text = form.text,
                error =
                    form.problem?.let {
                        when (it) {
                            RefProblem.Missing -> stringResource(Res.string.host_scan_ref_missing)
                            RefProblem.TooLong -> stringResource(Res.string.host_scan_ref_too_long, HostScanViewModel.REF_MAX)
                            RefProblem.Rejected -> stringResource(Res.string.host_scan_ref_rejected)
                        }
                    },
                onText = actions.onText,
                onSubmit = actions.onSubmit,
                onDismiss = actions.onDismiss,
            ),
        inSheet = inSheet,
    )
}

internal const val SCAN_TORCH_TAG = TicketScanner.TORCH_TAG
internal const val SCAN_TYPE_REF_TAG = TicketScanner.TYPE_REF_TAG
internal const val SCAN_ALLOW_TAG = TicketScanner.ALLOW_TAG
internal const val SCAN_SETTINGS_TAG = TicketScanner.SETTINGS_TAG
internal const val SCAN_RESULT_TAG = TicketScanner.RESULT_TAG
internal const val SCAN_NEXT_TAG = TicketScanner.NEXT_TAG
internal const val SCAN_RETRY_TAG = TicketScanner.RETRY_TAG
internal const val SCAN_UNDO_TAG = TicketScanner.UNDO_TAG
internal const val SCAN_REF_FIELD_TAG = TicketScanner.REF_FIELD_TAG
internal const val SCAN_REF_SUBMIT_TAG = TicketScanner.REF_SUBMIT_TAG
