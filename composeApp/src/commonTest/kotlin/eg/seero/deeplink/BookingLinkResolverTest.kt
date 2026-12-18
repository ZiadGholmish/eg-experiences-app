package eg.seero.deeplink

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** MDL-M2: where a booking link opens, from what the phone keeps only. */
class BookingLinkResolverTest {
    private fun resolver(
        kept: Set<String> = emptySet(),
        held: String? = null,
    ) = BookingLinkResolver(isKept = { it in kept }, heldRef = { held })

    @Test
    fun `a booking the phone keeps opens its ticket`() =
        runTest {
            assertEquals(BookingLinkTarget.Ticket, resolver(kept = setOf(REF)).targetOf(REF))
            assertEquals(BookingLinkTarget.Ticket, resolver(kept = setOf(REF), held = REF).targetOf(REF), "kept wins")
        }

    @Test
    fun `the phone's own hold opens its held seats`() =
        runTest {
            assertEquals(BookingLinkTarget.Hold, resolver(held = REF).targetOf(REF))
            assertEquals(BookingLinkTarget.Hold, resolver(held = REF.lowercase()).targetOf(REF))
        }

    @Test
    fun `a booking the phone does not know is the web page's`() =
        runTest {
            assertEquals(BookingLinkTarget.Web, resolver().targetOf(REF))
            assertEquals(BookingLinkTarget.Web, resolver(kept = setOf("BRL-OTHER001"), held = "BRL-OTHER002").targetOf(REF))
        }

    @Test
    fun `a store that cannot be read sends the link to the web page`() =
        runTest {
            val broken = BookingLinkResolver(isKept = { error("database closed") }, heldRef = { null })
            assertEquals(BookingLinkTarget.Web, broken.targetOf(REF))
        }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
    }
}
