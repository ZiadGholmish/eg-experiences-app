package eg.bahr.feature.booking.data

import eg.bahr.core.datastore.StoredTicketCode
import eg.bahr.core.datastore.TicketCodeStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/**
 * A boarding-code store that behaves like the DataStore behind the real one (M6-M1 review #1): edits run one at a time,
 * each written a moment after it starts, and a save once started is written even if its caller is cancelled. It records
 * every save and remove in order, and how many saves were still being written when each remove was asked for.
 */
internal class RecordingTicketCodes : TicketCodeStore {
    val codes = linkedMapOf<String, StoredTicketCode>()

    /** "save REF" / "remove REF", in the order they were written. */
    val log = mutableListOf<String>()

    /** For each remove, the saves still being written when it was asked for. */
    val savesInFlightAtRemove = mutableListOf<Int>()

    private var savesInFlight = 0
    private val edits = Mutex()

    override suspend fun code(ref: String): StoredTicketCode? = codes[ref]

    override suspend fun save(
        code: StoredTicketCode,
        now: Instant,
    ) {
        savesInFlight++
        try {
            withContext(NonCancellable) {
                edits.withLock {
                    delay(WRITE_MS)
                    codes[code.ref] = code
                    log += "save ${code.ref}"
                }
            }
        } finally {
            savesInFlight--
        }
    }

    override suspend fun remove(ref: String) {
        savesInFlightAtRemove += savesInFlight
        edits.withLock {
            codes.remove(ref)
            log += "remove $ref"
        }
    }

    override suspend fun clear() = edits.withLock { codes.clear() }

    private companion object {
        const val WRITE_MS = 10L
    }
}
