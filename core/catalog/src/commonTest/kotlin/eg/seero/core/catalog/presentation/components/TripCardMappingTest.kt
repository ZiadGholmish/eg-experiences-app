package eg.seero.core.catalog.presentation.components

import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.designsystem.components.SeeroBadge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TripCardMappingTest {
    @Test
    fun `every contract tone maps to its badge tone`() {
        assertEquals(SeeroBadge.Tone.Primary, badgeTone("primary"))
        assertEquals(SeeroBadge.Tone.Secondary, badgeTone("secondary"))
        assertEquals(SeeroBadge.Tone.Tertiary, badgeTone("tertiary"))
        assertEquals(SeeroBadge.Tone.Quaternary, badgeTone("quaternary"))
        assertEquals(SeeroBadge.Tone.Success, badgeTone("success"))
    }

    @Test
    fun `an unknown or missing tone is primary`() {
        assertEquals(SeeroBadge.Tone.Primary, badgeTone("ultraviolet"))
        assertEquals(SeeroBadge.Tone.Primary, badgeTone("SECONDARY"))
        assertEquals(SeeroBadge.Tone.Primary, badgeTone(null))
    }

    @Test
    fun `sold out shows zero seats whatever the count says`() {
        assertEquals(0, NextDepartureDto(seatsRemaining = 3, soldOut = true).seatsLeft())
        assertEquals(6, NextDepartureDto(seatsRemaining = 6, soldOut = false).seatsLeft())
        assertEquals(6, NextDepartureDto(seatsRemaining = 6).seatsLeft())
        assertNull(NextDepartureDto().seatsLeft())
    }
}
