package eg.seero.core.database

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The few `Booking` fields the store keeps beside the JSON, read from the contract's shape (openapi `Booking`). */
class BookingJsonTest {
    @Test
    fun `a booking keeps its ref - status - trip and the day its trip ends`() {
        val row = assertNotNull(storedBookingOf(booking(BOOKING)))

        assertEquals("BRL-7K4M2X9P", row.ref)
        assertEquals("CONFIRMED", row.status)
        assertEquals(LocalDate(2026, 11, 22), row.lastDay, "returnDate, not date: a multi-day trip ends later")
        assertEquals("burullus-dawn", row.tripSlug)
        assertEquals(booking(BOOKING), Json.parseToJsonElement(row.json).jsonObject, "the server's JSON as it came")
    }

    @Test
    fun `a day trip ends on its date - a booking without a usable date is not kept`() {
        assertEquals(LocalDate(2026, 11, 21), storedBookingOf(booking("""{"ref":"A","status":"HELD","date":"2026-11-21"}"""))?.lastDay)
        assertNull(storedBookingOf(booking("""{"ref":"A","status":"HELD"}""")))
        assertNull(storedBookingOf(booking("""{"ref":"A","status":"HELD","date":"soon"}""")))
        assertNull(storedBookingOf(booking("""{"status":"HELD","date":"2026-11-21"}""")))
    }

    @Test
    fun `the trip text - with the day's plan when getBooking sent it`() {
        val trip = assertNotNull(tripSnapshotOf(booking(BOOKING), "ar"))

        assertEquals("burullus-dawn", trip.slug)
        assertEquals("الفجر على بحيرة البرلس", trip.title)
        assertEquals("""{"url":"https://cdn.seero.eg/t/dawn.jpg","width":900,"height":560}""", trip.coverJson)
        assertEquals("""[{"time":"05:00","text":"Meet at the bus","kind":"transit","approximate":false}]""", trip.itineraryJson)
        assertEquals("ar", trip.language)
        assertNull(tripSnapshotOf(booking("""{"ref":"A","trip":{"title":"no slug"}}"""), "ar"))
    }

    private fun booking(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private companion object {
        /** openapi `Booking` as `getBooking` answers it since MO-B1 (with `trip.itinerary`). */
        const val BOOKING =
            """{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","serverNow":"2026-11-19T10:00:00Z","date":"2026-11-21",""" +
                """"returnDate":"2026-11-22","partySize":2,"total":{"amount":900,"currency":"EGP"},""" +
                """"trip":{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس",""" +
                """"cardImage":{"url":"https://cdn.seero.eg/t/dawn.jpg","width":900,"height":560},""" +
                """"itinerary":[{"time":"05:00","text":"Meet at the bus","kind":"transit","approximate":false}]}}"""
    }
}
