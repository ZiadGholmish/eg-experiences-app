package eg.seero.core.datastore

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** M5-M4's boarding codes left in preferences by an older version are dropped (MO-M2 keeps them in core:database). */
class LegacyTicketCodesTest {
    private val legacy = stringPreferencesKey("ticket_codes")
    private val language = stringPreferencesKey("language")

    @Test
    fun `the old codes go and nothing else does`() =
        runTest {
            val preferences = InMemoryPreferences(mutablePreferencesOf(legacy to "[{\"ref\":\"BRL-1\"}]", language to "en"))

            LegacyTicketCodes(preferences).forget()

            val after = preferences.data.first()
            assertNull(after[legacy])
            assertEquals("en", after[language])
        }

    @Test
    fun `with nothing left from the old version it writes nothing`() =
        runTest {
            val preferences = InMemoryPreferences(mutablePreferencesOf(language to "ar"))
            val before = preferences.data.first()

            LegacyTicketCodes(preferences).forget()

            assertEquals(before, preferences.data.first())
        }
}
