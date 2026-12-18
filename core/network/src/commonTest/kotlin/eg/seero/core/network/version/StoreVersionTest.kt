package eg.seero.core.network.version

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** openapi `AppVersion` (MU-B1): `MAJOR.MINOR[.PATCH]`, a suffix ignored, compared part by part as numbers. */
class StoreVersionTest {
    @Test
    fun `reads the contract's forms - the patch 0 when left out and a suffix ignored`() {
        assertEquals(StoreVersion(1, 4, 0), StoreVersion.parse("1.4.0"))
        assertEquals(StoreVersion(1, 4, 0), StoreVersion.parse("1.4"))
        // The local and dev flavors' version names.
        assertEquals(StoreVersion(0, 1, 0), StoreVersion.parse("0.1-local"))
        assertEquals(StoreVersion(2, 0, 3), StoreVersion.parse("2.0.3+build.7"))
        assertEquals("0.1.0", StoreVersion.parse("0.1-dev").toString())
    }

    @Test
    fun `garbled is no version - so it is never sent or compared`() {
        listOf(null, "", " ", "1", "v1.2", "1.2.3.4", "abc", "1..2", "99999999999.0").forEach {
            assertNull(StoreVersion.parse(it), "'$it'")
        }
    }

    @Test
    fun `compares as numbers - not as text`() {
        assertTrue(StoreVersion.parse("1.10.0")!! > StoreVersion.parse("1.9.9")!!)
        assertTrue(StoreVersion.parse("2.0")!! > StoreVersion.parse("1.99.99")!!)
        assertEquals(0, StoreVersion.parse("1.4")!!.compareTo(StoreVersion.parse("1.4.0-rc1")!!))
        assertTrue(StoreVersion.parse("0.1-local")!! < StoreVersion.parse("0.2.0")!!)
    }
}
