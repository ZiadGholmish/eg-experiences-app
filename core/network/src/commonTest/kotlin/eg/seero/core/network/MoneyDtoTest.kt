package eg.seero.core.network

import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Pins the wire shape of the contract's `Money` (openapi.yaml: `amount` int64 whole EGP, `amountPiastres` exact). */
class MoneyDtoTest {
    @Test
    fun `the openapi example decodes`() {
        val money =
            HttpClientFactory.json.decodeFromString<MoneyDto>("""{"amount":450,"amountPiastres":45000,"currency":"EGP"}""")

        assertEquals(MoneyDto(amount = 450, currencyCode = "EGP", amountPiastres = 45_000), money)
        assertEquals(45_000, money.exactPiastres)
    }

    @Test
    fun `a fractional price keeps its piastres`() {
        val money =
            HttpClientFactory.json.decodeFromString<MoneyDto>("""{"amount":451,"amountPiastres":45050,"currency":"EGP"}""")

        assertEquals(45_050, money.exactPiastres)
    }

    @Test
    fun `a server before M3-B3b sends no piastres and the whole pounds stand in`() {
        val money = HttpClientFactory.json.decodeFromString<MoneyDto>("""{"amount":450,"currency":"EGP"}""")

        assertNull(money.amountPiastres)
        assertEquals(45_000, money.exactPiastres)
    }

    @Test
    fun `a rounded-away refund is still more than nothing`() {
        // amount rounds 0.40 EGP half up to 0; only the piastres say there is money to refund.
        val money = HttpClientFactory.json.decodeFromString<MoneyDto>("""{"amount":0,"amountPiastres":40,"currency":"EGP"}""")

        assertEquals(40, money.exactPiastres)
    }

    @Test
    fun `exactPiastres is not sent back`() {
        val encoded = HttpClientFactory.json.encodeToString(MoneyDto.serializer(), MoneyDto(450, "EGP"))

        assertEquals("""{"amount":450,"currency":"EGP"}""", encoded)
    }

    @Test
    fun `a fractional amount is rejected rather than silently truncated`() {
        // The contract says whole pounds in `amount`; fractions travel in `amountPiastres`. A server sending 450.0 or
        // 450.5 is a contract break, and callApi surfaces it as AppError.Serialization instead of showing a rounded price.
        assertFailsWith<SerializationException> {
            HttpClientFactory.json.decodeFromString<MoneyDto>("""{"amount":450.0,"currency":"EGP"}""")
        }
    }
}
