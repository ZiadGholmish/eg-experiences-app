package eg.seero.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The offered app update (MU-M1): the newest version whose banner the traveller already answered ("Update" or "Not
 * now"), so the banner shows once per new version and never again for that one.
 */
interface UpdateOfferStore {
    /** The version last answered, as the server named it; null when none was. */
    val answeredVersion: Flow<String?>

    suspend fun answer(version: String)
}

class PreferencesUpdateOfferStore(
    private val dataStore: DataStore<Preferences>,
) : UpdateOfferStore {
    override val answeredVersion: Flow<String?> = dataStore.data.map { it[answeredKey] }

    override suspend fun answer(version: String) {
        dataStore.edit { preferences -> preferences[answeredKey] = version }
    }

    private companion object {
        val answeredKey = stringPreferencesKey("update_offer_answered_version")
    }
}
