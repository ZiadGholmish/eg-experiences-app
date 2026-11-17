package eg.bahr.push

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which pushes a tap opens by their `ref` (M3-M7 hold reminder; M6-M1 a booking's push). */
class PushOpenedTest {
    @Test
    fun `a hold reminder and a booking's push keep their ref - any other push drops it`() {
        assertEquals(REF, refToOpen("hold_expiring", REF))
        assertEquals(REF, refToOpen("booking_cancelled", REF))
        assertEquals(REF, refToOpen("booking_changed", REF))
        assertEquals(REF, refToOpen("host_message", REF))
        assertNull(refToOpen("broadcast", REF))
        assertNull(refToOpen("booking_refund", REF), "the contract sends no booking_refund push")
        assertNull(refToOpen(null, REF))
        assertNull(refToOpen("booking_cancelled", null))
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
    }
}
