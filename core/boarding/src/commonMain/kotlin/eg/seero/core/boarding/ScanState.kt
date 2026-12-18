package eg.seero.core.boarding

import eg.seero.core.common.result.AppError
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** Why a code or reference of this date does not board (openapi `Boarding.reason`); [Unknown]: none, or a new one. */
enum class NotValidReason { Unreadable, Revoked, NotToday, Unknown }

/** What the server said about one scan (`result`). [B] is the mode's `BoardedBooking` DTO. */
sealed interface ScanOutcome<out B> {
    /** Green: boarded now. [booking] says who (null only from a server that broke the contract). */
    data class Boarded<out B>(
        val booking: B?,
        val at: Instant?,
    ) : ScanOutcome<B>

    /** Amber: boarded before, at [at] (the first scan's time). */
    data class AlreadyBoarded<out B>(
        val booking: B?,
        val at: Instant?,
    ) : ScanOutcome<B>

    /** Red: not for this date ("not for this trip"); the server says nothing else, and neither does the app. */
    data object WrongDeparture : ScanOutcome<Nothing>

    /**
     * Red: a code that is not ours, or one of this date that does not board. [movedTo] (MR-B1, with [NotValidReason.Revoked]
     * only): the booking now stands on that date ("moved to …"); the traveller opens their new ticket.
     */
    data class NotValid(
        val reason: NotValidReason,
        val movedTo: LocalDate? = null,
    ) : ScanOutcome<Nothing>
}

/** A scan the server did not judge. */
sealed interface ScanProblem {
    /** No clear answer (network, timeout, 5xx): "Try again" sends the same scan with the same key. */
    data object NoAnswer : ScanProblem

    /** RATE_LIMITED: [at] from `retryAfter`, null when the server gave none. */
    data class TooMany(
        val at: Instant?,
    ) : ScanProblem

    /**
     * [BoardingRefusal.NotAvailable]: host mode, not this host's date (FORBIDDEN or NOT_FOUND, alike: M5-W1 review);
     * guide mode, no longer one of the guide's accepted dates (GUIDE_NOT_ASSIGNED or NOT_FOUND).
     */
    data object NotAvailable : ScanProblem

    data object Suspended : ScanProblem

    data class Other(
        val error: AppError,
    ) : ScanProblem
}

/** Why an undo was refused. */
sealed interface UndoProblem {
    /** BOARDING_UNDO_CLOSED: a boarding is undone on the departure's day only. */
    data object Closed : UndoProblem

    /** NOT_FOUND / FORBIDDEN (as the mode reads them): the booking is not on this date (any more). */
    data object NotAvailable : UndoProblem

    /** Anything else (no answer included): undoing is safe to send again. */
    data class Other(
        val error: AppError,
    ) : UndoProblem
}

sealed interface ScanPhase<out B> {
    /** The camera is looking for a code. */
    data object Looking : ScanPhase<Nothing>

    data object Checking : ScanPhase<Nothing>

    data class Result<out B>(
        val outcome: ScanOutcome<B>,
        val undoing: Boolean = false,
        val undoProblem: UndoProblem? = null,
    ) : ScanPhase<B>

    data class Failed(
        val problem: ScanProblem,
    ) : ScanPhase<Nothing>

    /** The boarding of [name] was undone: they read as not boarded on the manifest again. */
    data class Undone(
        val name: String?,
    ) : ScanPhase<Nothing>
}

enum class RefProblem { Missing, TooLong, Rejected }

/** "Type the reference" (the fallback when a code will not scan, or the camera is refused). */
data class RefForm(
    val text: String = "",
    val problem: RefProblem? = null,
)

/** The scanner's whole state; each mode names it (`HostScanUiState`, `GuideScanUiState`) for its own DTO. */
data class ScanUiState<out B>(
    val phase: ScanPhase<B> = ScanPhase.Looking,
    val torchOn: Boolean = false,
    val ref: RefForm? = null,
    /** The mode's sign-in ended while scanning: the screen goes back. */
    val signedOut: Boolean = false,
) {
    /** A scan or an undo is waiting for its answer: nothing new may start until it lands. */
    val busy: Boolean get() = phase == ScanPhase.Checking || (phase as? ScanPhase.Result)?.undoing == true

    /** Whether a code the camera reads now is taken: only while nothing else is on screen. */
    val looking: Boolean get() = phase == ScanPhase.Looking && ref == null
}
