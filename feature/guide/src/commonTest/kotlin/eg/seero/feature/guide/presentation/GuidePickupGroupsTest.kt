package eg.seero.feature.guide.presentation

import eg.seero.feature.guide.data.SIDI_GABER
import eg.seero.feature.guide.data.SMOUHA
import eg.seero.feature.guide.data.sampleDeparture
import eg.seero.feature.guide.data.sampleDepartureWithPickups
import eg.seero.feature.guide.presentation.components.pickupGroups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Guide mode's manifest-lite by pickup point (MK-M1). */
class GuidePickupGroupsTest {
    @Test
    fun `bookings group by pickup in route order - one naming none boards at the first`() {
        val groups = sampleDepartureWithPickups().pickupGroups()!!

        assertEquals(listOf(SIDI_GABER.id, SMOUHA.id), groups.map { it.pickup.pickup.id })
        assertEquals(listOf("BRL-7K4M2X9P", "BRL-9T2V6Y4K"), groups[0].travellers.map { it.ref })
        assertEquals(listOf("BRL-3N8Q5W2R"), groups[1].travellers.map { it.ref })
    }

    @Test
    fun `a date without several pickups is not grouped`() {
        assertNull(sampleDeparture().pickupGroups())
    }
}
