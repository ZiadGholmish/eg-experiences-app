package eg.bahr.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class TicketCodeStoreTest {
    private val now = Instant.parse("2026-11-20T10:00:00Z")

    private fun code(
        ref: String,
        payload: String = "AQEB-$ref",
        validUntil: String = "2026-11-22T00:00:00+02:00",
    ) = StoredTicketCode(ref = ref, qrPayload = payload, validFrom = "2026-11-21T00:00:00+02:00", validUntil = validUntil)

    @Test
    fun `nothing stored is no code`() =
        runTest {
            assertNull(PreferencesTicketCodeStore(InMemoryPreferences()).code("BRL-1"))
        }

    @Test
    fun `a code is kept with every field and a newer one for the same booking replaces it`() =
        runTest {
            val store = PreferencesTicketCodeStore(InMemoryPreferences())
            store.save(code("BRL-1", payload = "old"), now)
            store.save(code("BRL-2"), now)

            store.save(code("BRL-1", payload = "new"), now)

            assertEquals(code("BRL-1", payload = "new"), store.code("BRL-1"))
            assertEquals(code("BRL-2"), store.code("BRL-2"))
        }

    @Test
    fun `saving drops the codes whose day is over and those that do not parse`() =
        runTest {
            val store = PreferencesTicketCodeStore(InMemoryPreferences())
            store.save(code("BRL-past", validUntil = "2026-11-20T00:00:00+02:00"), Instant.parse("2026-11-19T10:00:00Z"))
            store.save(code("BRL-bad", validUntil = "tomorrow"), Instant.parse("2026-11-19T10:00:00Z"))

            store.save(code("BRL-1"), now)

            assertNull(store.code("BRL-past"))
            assertNull(store.code("BRL-bad"))
            assertEquals(code("BRL-1"), store.code("BRL-1"))
        }

    @Test
    fun `past the cap the oldest falls off`() =
        runTest {
            val store = PreferencesTicketCodeStore(InMemoryPreferences())
            repeat(MAX_STORED_TICKET_CODES + 1) { store.save(code("BRL-$it"), now) }

            assertNull(store.code("BRL-0"))
            assertEquals(code("BRL-$MAX_STORED_TICKET_CODES"), store.code("BRL-$MAX_STORED_TICKET_CODES"))
        }

    @Test
    fun `remove forgets one booking's code and clear forgets them all`() =
        runTest {
            val preferences = InMemoryPreferences()
            val store = PreferencesTicketCodeStore(preferences)
            store.save(code("BRL-1"), now)
            store.save(code("BRL-2"), now)
            store.save(code("BRL-3"), now)

            store.remove("BRL-1")
            store.remove("BRL-unknown")
            assertNull(store.code("BRL-1"))
            assertEquals(code("BRL-2"), store.code("BRL-2"))

            store.clear()
            assertNull(store.code("BRL-2"))
            assertNull(preferences.data.first()[stringPreferencesKey("ticket_codes")])
        }

    @Test
    fun `a payload that no longer parses reads as no codes`() =
        runTest {
            val store =
                PreferencesTicketCodeStore(
                    InMemoryPreferences(
                        mutablePreferencesOf(
                            stringPreferencesKey("ticket_codes") to "{not json",
                        ),
                    ),
                )

            assertNull(store.code("BRL-1"))
            store.save(code("BRL-1"), now)
            assertEquals(code("BRL-1"), store.code("BRL-1"))
        }

    /**
     * M5-M4 review #5: a cancelled or past ticket asks to forget its code on every view; with none kept, nothing changes
     * (DataStore writes only data that differs). Since M6-M1 the remove is still an edit, so it is ordered after a save.
     */
    @Test
    fun `removing a code that is not kept changes nothing`() =
        runTest {
            val preferences = CountingPreferences(InMemoryPreferences())
            val store = PreferencesTicketCodeStore(preferences)
            store.save(code("BRL-1"), now)
            val changes = preferences.changes

            store.remove("BRL-unknown")
            store.clear()
            store.clear()

            assertEquals(changes + 1, preferences.changes, "only the first clear had something to forget")
        }

    /**
     * M6-M1 review #1: a code read finishing as its booking is cancelled saves the code while the cancel forgets it. The
     * save is still being written when the remove arrives; the remove must wait for it and win, not read the store
     * before the save lands and skip.
     */
    @Test
    fun `a remove arriving while a save is being written runs after it - the code is gone`() =
        runTest {
            val preferences = SlowPreferences()
            val store = PreferencesTicketCodeStore(preferences)

            val saving = launch { store.save(code("BRL-1"), now) }
            runCurrent() // the save is in its edit, not written yet
            val removing = launch { store.remove("BRL-1") }
            advanceUntilIdle()
            saving.join()
            removing.join()

            assertNull(store.code("BRL-1"))
        }

    /** Edits one at a time, each written a moment after it is worked out, as a file-backed DataStore does. */
    private class SlowPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val writing = Mutex()
        override val data = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            writing.withLock {
                val next = transform(state.value)
                delay(WRITE_MS)
                state.value = next
                next
            }

        private companion object {
            const val WRITE_MS = 10L
        }
    }

    private class CountingPreferences(
        private val inner: DataStore<Preferences>,
    ) : DataStore<Preferences> {
        /** Edits that changed the data: the ones a file-backed DataStore writes. */
        var changes = 0
            private set

        override val data = inner.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val before = inner.data.first()
            return inner.updateData(transform).also { if (it != before) changes++ }
        }
    }
}
