package eg.seero.deeplink

import co.touchlab.kermit.Logger
import kotlin.coroutines.cancellation.CancellationException

/** Where a booking link (MDL-M2, `/b/{ref}`) opens. */
internal enum class BookingLinkTarget {
    /** The booking's ticket (its details): this phone keeps the booking, the signed-in account's (My trips). */
    Ticket,

    /** The held seats: the booking is the hold this phone placed and has not seen end (a guest's, before paying). */
    Hold,

    /** The booking's web page in the browser, which asks for the phone number: the phone knows nothing of it. */
    Web,
}

/**
 * Decides where a booking link opens (MDL-M2) from what the phone keeps, never the network: a link must open at once,
 * offline too, and a booking the phone does not know is the web page's to show (it asks for the phone number; the app's
 * ticket needs the account). [isKept] says whether the phone's bookings store has [ref] (core:database, the signed-in
 * account's: a details read or a My trips row); [heldRef] is the hold this phone placed (core:datastore), if any.
 */
internal class BookingLinkResolver(
    private val isKept: suspend (ref: String) -> Boolean,
    private val heldRef: suspend () -> String?,
) {
    suspend fun targetOf(ref: String): BookingLinkTarget =
        try {
            when {
                isKept(ref) -> BookingLinkTarget.Ticket
                heldRef().equals(ref, ignoreCase = true) -> BookingLinkTarget.Hold
                else -> BookingLinkTarget.Web
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            // A store that cannot be read: the web page still shows the booking.
            log.w(failed) { "Booking link: the phone's bookings not read" }
            BookingLinkTarget.Web
        }

    private companion object {
        val log = Logger.withTag("BookingLink")
    }
}

/**
 * Opens a web page in the browser, never in this app (MDL-M2): the app claims `/b/` itself, so a plain "view this URL"
 * would come straight back to it. Android picks a browser by package, iOS shows it in Safari's sheet.
 */
internal fun interface WebPageOpener {
    fun open(url: String)
}

/** This platform's [WebPageOpener]. */
internal expect fun platformWebPageOpener(): WebPageOpener
