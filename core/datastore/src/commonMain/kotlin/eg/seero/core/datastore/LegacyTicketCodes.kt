package eg.seero.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/**
 * The preferences key where M5-M4 kept the boarding codes it had shown, before MO-M2 moved them into core:database with
 * the bookings. A code boards whoever shows it, so a phone updated from that version must not keep them here: [forget]
 * drops the key once at launch. The codes are not moved across; the first refresh with a signal fetches them again.
 */
class LegacyTicketCodes(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun forget() {
        // Read first: no edit (and no file write) on every launch once the key is gone.
        if (dataStore.data.first()[key] != null) dataStore.edit { it.remove(key) }
    }

    private companion object {
        /** The key M5-M4's `PreferencesTicketCodeStore` wrote: one JSON array of codes. */
        val key = stringPreferencesKey("ticket_codes")
    }
}
