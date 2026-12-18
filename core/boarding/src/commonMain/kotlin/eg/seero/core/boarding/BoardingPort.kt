package eg.seero.core.boarding

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import kotlinx.coroutines.flow.Flow

/** One scan sent to the server: a code the camera read, or a reference typed by hand. */
sealed interface BoardingScan {
    data class Code(
        val payload: String,
    ) : BoardingScan {
        // A ticket code is a bearer credential for the day: never in a log line.
        override fun toString(): String = "Code(…)"
    }

    data class Typed(
        val ref: String,
    ) : BoardingScan
}

/**
 * Who boarded, as a mode's `BoardedBooking` DTO carries it. The engine needs only these two: [ref] to undo the boarding,
 * [name] to say whose it was. Everything else (party size, paid) is the mode's to show.
 */
interface BoardedTraveller {
    val ref: String
    val name: String
}

/**
 * The server's answer to one scan (openapi `Boarding` for host mode, `GuideBoarding` for guide mode: the same shape and
 * values). Each mode's DTO implements it, so the engine reads one shape and each DTO stays field for field the contract's.
 */
interface BoardingAnswer<out B : BoardedTraveller> {
    val result: String
    val booking: B?
    val boardedAt: String?
    val reason: String?

    /**
     * Since MR-B1, with `REVOKED` only: the booking was moved to another date of the trip, and this is that date (ISO,
     * Cairo). A mode whose DTO does not carry it answers null.
     */
    val movedTo: String? get() = null

    companion object {
        const val BOARDED = "BOARDED"
        const val ALREADY_BOARDED = "ALREADY_BOARDED"
        const val WRONG_DEPARTURE = "WRONG_DEPARTURE"
        const val NOT_VALID = "NOT_VALID"

        const val REASON_UNREADABLE = "UNREADABLE"
        const val REASON_REVOKED = "REVOKED"
        const val REASON_NOT_TODAY = "NOT_TODAY"
    }
}

/** What a refused request means to the scanner, in the mode's own rules ([BoardingPort.refusal]). */
enum class BoardingRefusal {
    /** The host or the guide is suspended: every route refuses until staff lift it. */
    Suspended,

    /** Not this host's date / no longer one of the guide's accepted dates (each mode says which codes mean it). */
    NotAvailable,

    /** Anything else: the engine looks at the code itself (validation, rate limit, no answer). */
    Other,
}

/**
 * The seam between the one scan engine and a mode (MG-M3): one departure's board and undo calls on that mode's routes,
 * its sign-in, and how it reads a refusal. Host mode answers it over `/api/v1/host/` and its own session; guide mode
 * over `/api/v1/guide/` and the traveller's sign-in.
 *
 * Neither call is ever retried by the engine on its own: "Try again" is the user's, with the same key.
 */
interface BoardingPort<out B : BoardedTraveller> {
    /** True once this mode's sign-in has ended: the scanner leaves (a manifest holds travellers' details). */
    val signedOut: Flow<Boolean>

    /** Which sign-in an answer belongs to: an answer that comes back under another one is dropped (MG-M2 review #4). */
    val currentSignIn: Long

    suspend fun board(
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingAnswer<B>>

    suspend fun undo(ref: String): AppResult<Unit>

    /** How this mode reads a refused board or undo: host and guide routes name different reasons. */
    fun refusal(error: AppError): BoardingRefusal
}
