package eg.seero.feature.hostworkspace.presentation

import eg.seero.feature.hostworkspace.data.GuideQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** HG-M1: what the host types: a guide's code or mobile number (the web's `readGuideSearch`), and a fee in pounds. */
class HostGuideRulesTest {
    @Test
    fun `a code reads in any case with spaces - a dash and Arabic-Indic digits`() {
        assertEquals(GuideQuery.Code("K7M2QX"), readGuideQuery(" k7m-2qx ").getOrThrow())
        assertEquals(GuideQuery.Code("K7M2QX"), readGuideQuery("K٧M٢QX").getOrThrow())
    }

    @Test
    fun `a mobile number reads in its national form`() {
        assertEquals(GuideQuery.Phone("01001234567"), readGuideQuery("+20 100 123 4567").getOrThrow())
        assertEquals(GuideQuery.Phone("01001234567"), readGuideQuery("٠١٠٠١٢٣٤٥٦٧").getOrThrow())
    }

    @Test
    fun `a code with I or O - a short code or a landline is refused`() {
        listOf("K7M2QI", "K7M2Q", "0233334444", "hello").forEach { typed ->
            assertEquals(GuideQueryProblem.Invalid, (readGuideQuery(typed).exceptionOrNull() as GuideQueryError).problem, typed)
        }
        assertEquals(GuideQueryProblem.Required, (readGuideQuery("  ").exceptionOrNull() as GuideQueryError).problem)
    }

    @Test
    fun `a fee reads in piastres from pounds with up to two decimals`() {
        assertEquals(null, readFeePiastres("  ").getOrThrow())
        assertEquals(50000L, readFeePiastres("500").getOrThrow())
        assertEquals(45050L, readFeePiastres("450.5").getOrThrow())
        assertEquals(45005L, readFeePiastres("450,05").getOrThrow())
        assertEquals(45050L, readFeePiastres("٤٥٠٫٥٠").getOrThrow())
    }

    @Test
    fun `a fee that is zero - negative - too precise or not a number is refused`() {
        listOf("0", "0.00", "-5", "12.345", "abc", "1.2.3", "99999999").forEach { typed ->
            assertTrue(readFeePiastres(typed).isFailure, typed)
        }
    }
}
