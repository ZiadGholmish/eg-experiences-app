package eg.seero.feature.guide.presentation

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
import eg.seero.core.localization.generated.resources.guide_not_assigned_title
import eg.seero.core.localization.generated.resources.guide_suspended_body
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
import eg.seero.core.localization.generated.resources.host_scan_unreadable
import eg.seero.core.localization.generated.resources.host_scan_who
import eg.seero.core.localization.generated.resources.host_scan_wrong
import eg.seero.core.localization.generated.resources.host_scan_wrong_body
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.core.localization.generated.resources.scan_boards_at
import eg.seero.core.localization.generated.resources.scan_moved_to
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.GuideBoardedBookingDto
import eg.seero.feature.guide.presentation.components.cairoTime
import eg.seero.feature.guide.presentation.components.pickupLine
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Scanning tickets on a date the guide accepted (MG-M2): host mode's scanner (M5-M5, core:designsystem's
 * [TicketScanner]) on the guide's routes. The same results in the same words, without the host's "not paid yet" (a
 * guide never sees money) and with the guide's own refusals (suspended, not on this trip any more).
 */
@Composable
internal fun GuideScanScreen(
    departureId: String,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuideScanViewModel = koinViewModel(key = "guide_scan_$departureId") { parametersOf(departureId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    TicketScanner(
        props =
            scannerProps(
                state,
                GuideScanActions(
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
        GuideRefSheet(form, onText = viewModel::onRefText, onSubmit = viewModel::submitRef, onDismiss = viewModel::closeRef)
    }
}

internal class GuideScanActions(
    val onBack: () -> Unit = {},
    val onTorch: () -> Unit = {},
    val onTypeRef: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onUndo: () -> Unit = {},
)

/** Stateless, for the screenshot tests ([camera]: a plain ground there; Robolectric has no camera). */
@Composable
internal fun GuideScanContent(
    state: GuideScanUiState,
    access: CameraAccess,
    camera: @Composable (Modifier) -> Unit,
) {
    TicketScannerContent(
        props = scannerProps(state, GuideScanActions()),
        access = access,
        torchAvailable = true,
        camera = camera,
    )
}

/** The reference form, with the guide's words for what is wrong with it. [inSheet] false for the screenshot tests. */
@Composable
internal fun GuideRefSheet(
    form: RefForm,
    onText: (String) -> Unit = {},
    onSubmit: () -> Unit = {},
    onDismiss: () -> Unit = {},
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
                            RefProblem.TooLong -> stringResource(Res.string.host_scan_ref_too_long, GuideScanViewModel.REF_MAX)
                            RefProblem.Rejected -> stringResource(Res.string.host_scan_ref_rejected)
                        }
                    },
                onText = onText,
                onSubmit = onSubmit,
                onDismiss = onDismiss,
            ),
        inSheet = inSheet,
    )
}

@Composable
private fun scannerProps(
    state: GuideScanUiState,
    actions: GuideScanActions,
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

/** The result panel of [phase]; null while the camera is looking. */
@Composable
private fun scanPanel(phase: ScanPhase<GuideBoardedBookingDto>): TicketScanner.Panel? {
    val result = phase as? ScanPhase.Result
    val canUndo =
        when (val outcome = result?.outcome) {
            is ScanOutcome.Boarded -> outcome.booking != null
            is ScanOutcome.AlreadyBoarded -> outcome.booking != null
            else -> false
        }
    val notice =
        result?.undoProblem?.let {
            when (it) {
                UndoProblem.Closed -> stringResource(Res.string.host_scan_undo_closed)
                UndoProblem.NotAvailable -> stringResource(Res.string.host_scan_undo_not_available)
                is UndoProblem.Other -> it.error.localizedMessage()
            }
        }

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
        is ScanPhase.Failed -> panel(TicketScanner.Tone.Neutral, problemText(phase.problem))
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

/** The name on its own line, then "2 seats · BRL-…" (the reference left to right). Never whether it was paid. */
@Composable
private fun bookingLines(booking: GuideBoardedBookingDto?): List<String> {
    booking ?: return emptyList()
    val seats = pluralStringResource(Res.plurals.host_seats_count, booking.partySize, booking.partySize)
    // MK-M1: where this party boards, so one at the wrong stop shows.
    val boardsAt =
        booking.pickup?.let { pickup ->
            stringResource(Res.string.scan_boards_at, pickupLine(pickup, runCatching { LocalDate.parse(booking.date) }.getOrNull()))
        }
    return listOfNotNull(booking.name, stringResource(Res.string.host_scan_who, seats, SeeroFormat.ltr(booking.ref)), boardsAt)
}

@Composable
private fun problemText(problem: ScanProblem): String =
    when (problem) {
        ScanProblem.NoAnswer -> stringResource(Res.string.host_scan_no_answer)
        is ScanProblem.TooMany ->
            problem.at?.let { stringResource(Res.string.host_scan_too_many, SeeroFormat.ltr(cairoTime(it))) }
                ?: stringResource(Res.string.host_scan_too_many_unknown)
        ScanProblem.NotAvailable -> stringResource(Res.string.guide_not_assigned_title)
        ScanProblem.Suspended -> stringResource(Res.string.guide_suspended_body)
        is ScanProblem.Other -> problem.error.localizedMessage()
    }
