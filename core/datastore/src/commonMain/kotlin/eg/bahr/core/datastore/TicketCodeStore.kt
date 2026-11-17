package eg.bahr.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * A booking's boarding QR code as the server last sent it (openapi `TicketCode`, M5-M4), so the ticket still shows it
 * at the bus with no signal (PLAN §6 "Offline"). Primitives only, as the server sent them: [validFrom] and
 * [validUntil] are ISO-8601 instants with the Cairo offset. The booking feature decides when one may be shown.
 */
@Serializable
data class StoredTicketCode(
    val ref: String,
    val qrPayload: String,
    val validFrom: String,
    val validUntil: String,
)

/**
 * The boarding codes this device has shown, one per booking reference.
 *
 * A code boards whoever shows it, so it is kept only while it can still board anyone: [save] drops the codes whose
 * day is over, and the booking feature removes a code as soon as the server says the booking has none (cancelled,
 * moved, refunded) and clears them all when nobody is signed in.
 */
interface TicketCodeStore {
    /** The code kept for [ref], or null. Whether it is still valid is the caller's to judge. */
    suspend fun code(ref: String): StoredTicketCode?

    /**
     * Keeps [code], replacing an earlier one for the same booking, and drops every code whose `validUntil` is not after
     * [now] (or does not parse). Past [MAX_STORED_TICKET_CODES], the oldest falls off.
     */
    suspend fun save(
        code: StoredTicketCode,
        now: Instant,
    )

    /**
     * Forgets the code for [ref]; a reference not stored is ignored. Ordered after any [save] already started, so a code
     * saved while it is being forgotten does not survive it.
     */
    suspend fun remove(ref: String)

    /** Forgets every code (signed out). */
    suspend fun clear()
}

/**
 * More bookings than anyone has on the go at once, so a bug that saves in a loop cannot grow the preferences file
 * without end.
 */
const val MAX_STORED_TICKET_CODES = 10

/** One preferences key holding a JSON array, as the waiting-list joins are kept. A payload that no longer parses reads as none. */
class PreferencesTicketCodeStore(
    private val dataStore: DataStore<Preferences>,
) : TicketCodeStore {
    override suspend fun code(ref: String): StoredTicketCode? = decode(dataStore.data.first()[key]).lastOrNull { it.ref == ref }

    override suspend fun save(
        code: StoredTicketCode,
        now: Instant,
    ) {
        dataStore.edit { preferences ->
            val kept = decode(preferences[key]).filter { it.ref != code.ref && it.isValidAfter(now) }
            preferences[key] = json.encodeToString(serializer, (kept + code).takeLast(MAX_STORED_TICKET_CODES))
        }
    }

    override suspend fun remove(ref: String) {
        // Always an edit, never a read first (M6-M1 review #1): edits run one after another, so this one runs after a
        // save already on its way (a code read finishing as the booking is cancelled) and removes what it wrote. A read
        // outside the edit could see the store before that save landed, skip, and leave a cancelled booking's code.
        // An edit that changes nothing is not written: DataStore writes only data that differs (the M5-M4 #5 concern).
        dataStore.edit { preferences ->
            val stored = decode(preferences[key])
            val kept = stored.filter { it.ref != ref }
            when {
                kept.size == stored.size -> Unit
                kept.isEmpty() -> preferences.remove(key)
                else -> preferences[key] = json.encodeToString(serializer, kept)
            }
        }
    }

    override suspend fun clear() {
        // Read first: skips queueing an edit when nothing is kept (DataStore would not write an unchanged file anyway).
        // Safe here, unlike in [remove]: sign-out has no save it could race (M6-M1 review #7).
        if (dataStore.data.first()[key] != null) dataStore.edit { it.remove(key) }
    }

    private fun StoredTicketCode.isValidAfter(now: Instant): Boolean =
        try {
            Instant.parse(validUntil) > now
        } catch (_: IllegalArgumentException) {
            false
        }

    private fun decode(raw: String?): List<StoredTicketCode> =
        raw?.let {
            try {
                json.decodeFromString(serializer, it)
            } catch (_: SerializationException) {
                emptyList()
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        } ?: emptyList()

    private companion object {
        val key = stringPreferencesKey("ticket_codes")
        val serializer = ListSerializer(StoredTicketCode.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
