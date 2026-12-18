package eg.seero.push

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which pushes a tap opens by their `ref` (M3-M7 hold reminder; M6-M1 a booking's push) or `assignmentId` (MG-M2). */
class PushOpenedTest {
    @Test
    fun `a hold reminder and a booking's push keep their ref - any other push drops it`() {
        assertEquals(REF, refToOpen("hold_expiring", REF))
        assertEquals(REF, refToOpen("booking_cancelled", REF))
        assertEquals(REF, refToOpen("booking_changed", REF))
        assertEquals(REF, refToOpen("booking_date_changed", REF), "MR-M1: a booking moved to another date")
        assertEquals(REF, refToOpen("host_message", REF))
        assertNull(refToOpen("broadcast", REF))
        assertNull(refToOpen("booking_refund", REF), "the contract sends no booking_refund push")
        assertNull(refToOpen(null, REF))
        assertNull(refToOpen("booking_cancelled", null))
    }

    @Test
    fun `a guide_assignment push keeps its assignment id - any other push drops it - MG-M2`() {
        assertEquals(ASSIGNMENT, assignmentToOpen("guide_assignment", ASSIGNMENT))
        assertNull(assignmentToOpen("booking_changed", ASSIGNMENT))
        assertNull(assignmentToOpen(null, ASSIGNMENT))
        assertNull(assignmentToOpen("guide_assignment", null))
    }

    private companion object {
        const val ASSIGNMENT = "7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d"
        const val REF = "BRL-7K4M2X9P"
    }
}
