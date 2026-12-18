package eg.seero.feature.booking.presentation

import eg.seero.feature.booking.data.BookingFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** "Directions to the meeting point" (MO-M3): built from the booking alone, so it works from the copy kept offline. */
class DirectionsTest {
    private val booking = BookingFixtures.heldBooking(status = "CONFIRMED")

    @Test
    fun `the meeting point is the booking's own place - and the web fallback leads there`() {
        val point = booking.copy(departure = booking.departure?.copy(lat = 30.0478, lng = 31.2336)).meetingPoint()

        assertEquals(MeetingPoint(30.0478, 31.2336), point)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=30.0478,31.2336", point?.webDirectionsUrl())
    }

    @Test
    fun `no place - or a place without its point - offers no directions`() {
        assertNull(booking.copy(departure = null).meetingPoint())
        assertNull(booking.copy(departure = booking.departure?.copy(lat = null, lng = null)).meetingPoint())
    }
}
