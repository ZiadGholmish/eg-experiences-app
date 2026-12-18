package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.feature.booking.model.GuestRequest
import eg.seero.feature.booking.model.PayerRequest
import eg.seero.feature.booking.model.PlaceHoldRequest
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.model.StartPaymentRequest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Promo codes (MPC-M1) through the app's real client on a MockEngine: `previewPromoCode` and its two 200s, the code on
 * `placeHold` and `startPayment` (a blank one kept, none left out), the priced `HeldSeats` and `Booking`, the refusals,
 * and the discount kept with the booking for the offline ticket. Payloads built field for field from openapi
 * `PromoPreview`, `HeldSeats`, `Booking`, `AppliedPromo` and `ApiError` (the contract has no examples for these).
 */
class PromoApiTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val kept = FakeBookingStore()

    private fun repository(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): DefaultBookingRepository {
        val engine =
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        val client = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), MemoryTicketCodes(), kept)
    }

    private fun sentBody(): Map<String, String> {
        val body = requests.last().body
        val text = (body as? TextContent)?.text ?: (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        // The top level's plain values (a payment's `payer` is an object, not compared here).
        return Json
            .parseToJsonElement(text)
            .jsonObject
            .filterValues { it is JsonPrimitive }
            .mapValues { it.value.jsonPrimitive.content }
    }

    @Test
    fun `previews a code with the contract's body and decodes the discounted price`() =
        runTest {
            val result = repository(APPLIES).previewPromo(PromoPreviewRequest("summer25", DEPARTURE, partySize = 2))

            val sent = requests.single()
            assertEquals(HttpMethod.Post, sent.method)
            assertEquals("/api/v1/promo/preview", sent.url.encodedPath)
            assertEquals(mapOf("code" to "summer25", "departureId" to DEPARTURE, "partySize" to "2"), sentBody())
            val preview = (result as AppResult.Success).data
            assertTrue(preview.applies)
            assertNull(preview.refusal)
            assertEquals(MoneyDto(1000, "EGP", 100000), preview.listTotal)
            assertEquals(MoneyDto(250, "EGP", 25000), preview.discount)
            assertEquals(MoneyDto(750, "EGP", 75000), preview.total)
        }

    @Test
    fun `a refused code is a 200 with its reason - and a reason this app does not know still decodes`() =
        runTest {
            val refused = (repository(REFUSED).previewPromo(PromoPreviewRequest("OLD10", DEPARTURE, 2)) as AppResult.Success).data
            assertFalse(refused.applies)
            assertEquals(ApiErrorReasons.PROMO_EXPIRED, refused.refusal)

            val future =
                (
                    repository(
                        REFUSED.replace("PROMO_EXPIRED", "PROMO_NEW_RULE"),
                    ).previewPromo(PromoPreviewRequest("OLD10", DEPARTURE, 2)) as AppResult.Success
                ).data
            assertEquals("PROMO_NEW_RULE", future.refusal)
        }

    @Test
    fun `too many previews is RATE_LIMITED`() =
        runTest {
            val error =
                (
                    repository(
                        RATE_LIMITED,
                        HttpStatusCode.TooManyRequests,
                    ).previewPromo(PromoPreviewRequest("SUMMER25", DEPARTURE, 2)) as AppResult.Failure
                ).error
            assertIs<AppError.Api>(error)
            assertEquals(ApiErrorCodes.RATE_LIMITED, error.code)
        }

    @Test
    fun `a hold carries the link's code and decodes the price before it and the code`() =
        runTest {
            val request =
                PlaceHoldRequest(DEPARTURE, 2, GuestRequest(name = "Nada Hassan", phone = "+201001234567"), promoCode = "SUMMER25")
            val held = (repository(HELD_WITH_PROMO, HttpStatusCode.Created).placeHold(request) as AppResult.Success).data

            val body =
                Json
                    .parseToJsonElement(
                        (requests.single().body as OutgoingContent.ByteArrayContent).bytes().decodeToString(),
                    ).jsonObject
            assertEquals("SUMMER25", body["promoCode"]?.jsonPrimitive?.content)
            assertEquals(MoneyDto(750, "EGP", 75000), held.total)
            assertEquals(MoneyDto(1000, "EGP", 100000), held.listTotal)
            assertEquals("SUMMER25", held.promo?.code)
            assertEquals(MoneyDto(250, "EGP", 25000), held.promo?.discount)
        }

    @Test
    fun `a hold refused for its code is CONFLICT with the PROMO reason`() =
        runTest {
            val request = PlaceHoldRequest(DEPARTURE, 2, GuestRequest(name = "Nada Hassan", phone = "+201001234567"), promoCode = "USEDUP")
            val error = (repository(EXHAUSTED, HttpStatusCode.Conflict).placeHold(request) as AppResult.Failure).error
            assertIs<AppError.Api>(error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.PROMO_EXHAUSTED, error.reason)
        }

    @Test
    fun `a payment sends a new code - a blank one to take the hold's off - and leaves it out to keep the hold's`() =
        runTest {
            val payer = PayerRequest(name = "Nada Hassan", phone = "01000000402")
            repository(STARTED).startPayment(REF, StartPaymentRequest(method = "card", payer = payer, promoCode = "EID10"))
            assertEquals("EID10", sentBody()["promoCode"])
            repository(STARTED).startPayment(REF, StartPaymentRequest(method = "card", payer = payer, promoCode = ""))
            assertEquals("", sentBody()["promoCode"])
            repository(STARTED).startPayment(REF, StartPaymentRequest(method = "card", payer = payer))
            assertFalse("promoCode" in sentBody())
        }

    @Test
    fun `a price that moved before the payment started is CONFLICT PRICE_CHANGED`() =
        runTest {
            val payer = PayerRequest(name = "Nada Hassan", phone = "01000000402")
            val error =
                (
                    repository(
                        PRICE_CHANGED,
                        HttpStatusCode.Conflict,
                    ).startPayment(REF, StartPaymentRequest("card", payer)) as AppResult.Failure
                ).error
            assertIs<AppError.Api>(error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.PRICE_CHANGED, error.reason)
        }

    @Test
    fun `a paid booking's discount is read - and kept with it for the offline ticket`() =
        runTest {
            val booking = (repository(CONFIRMED_WITH_PROMO).bookingByRef(REF) as AppResult.Success).data
            assertEquals(MoneyDto(1000, "EGP", 100000), booking.listTotal)
            assertEquals("SUMMER25", booking.promo?.code)

            // Offline (MO-M1): the kept answer brings the discount back.
            val offline = assertNotNull(repository(CONFIRMED_WITH_PROMO).keptBooking(REF)).booking
            assertEquals("SUMMER25", offline.promo?.code)
            assertEquals(MoneyDto(250, "EGP", 25000), offline.promo?.discount)
        }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(
                tokens =
                    AuthTokens(
                        accessToken = "access",
                        accessTokenExpiresAt = "2099-01-01T00:00:00Z",
                        refreshToken = "refresh",
                        refreshTokenExpiresAt = "2099-01-01T00:00:00Z",
                    ),
            )

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val BASE_URL = "http://localhost/api/v1/"
        const val REF = "BRL-7K4M2X9P"
        const val DEPARTURE = "0199c3a0-5eed-7000-8000-000000000601"

        val APPLIES =
            """
            {"success":true,"data":{"code":"SUMMER25","applies":true,"listTotal":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},
            "discount":{"amount":250,"amountPiastres":25000,"currency":"EGP"},"total":{"amount":750,"amountPiastres":75000,"currency":"EGP"}},
            "error":null}
            """.trimIndent()

        val REFUSED =
            """
            {"success":true,"data":{"code":"OLD10","applies":false,"refusal":"PROMO_EXPIRED",
            "listTotal":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},"discount":{"amount":0,"amountPiastres":0,"currency":"EGP"},
            "total":{"amount":1000,"amountPiastres":100000,"currency":"EGP"}},"error":null}
            """.trimIndent()

        val RATE_LIMITED =
            """
            {"success":false,"data":null,"error":{"code":"RATE_LIMITED","message":"Too many requests","traceId":"t-1"}}
            """.trimIndent()

        val HELD_WITH_PROMO =
            """
            {"success":true,"data":{"ref":"$REF","departureId":"$DEPARTURE","partySize":2,
            "pricePerPerson":{"amount":500,"amountPiastres":50000,"currency":"EGP"},"total":{"amount":750,"amountPiastres":75000,"currency":"EGP"},
            "holdExpiresAt":"2026-10-09T22:42:30+03:00","serverNow":"2026-10-09T22:27:30+03:00","seatsRemaining":10,
            "listTotal":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},
            "promo":{"code":"SUMMER25","discount":{"amount":250,"amountPiastres":25000,"currency":"EGP"}}}}
            """.trimIndent()

        val EXHAUSTED =
            """
            {"success":false,"data":null,"error":{"code":"CONFLICT","reason":"PROMO_EXHAUSTED","message":"Used up","traceId":"t-2"}}
            """.trimIndent()

        val PRICE_CHANGED =
            """
            {"success":false,"data":null,"error":{"code":"CONFLICT","reason":"PRICE_CHANGED","message":"Price changed","traceId":"t-3"}}
            """.trimIndent()

        val STARTED =
            """
            {"success":true,"data":{"paymentId":"0199c3a0-5eed-7000-8000-000000000a01","action":{"type":"REDIRECT",
            "url":"https://accept.paymob.com/x"},"holdExpiresAt":"2026-10-09T22:42:30+03:00"}}
            """.trimIndent()

        val CONFIRMED_WITH_PROMO =
            """
            {"success":true,"data":{"ref":"$REF","status":"CONFIRMED","serverNow":"2026-10-09T22:30:00+03:00",
            "trip":{"slug":"burullus-dawn","title":"Dawn on Lake Burullus"},"date":"2026-11-07","dayLabel":"Sat 7 Nov",
            "partySize":2,"total":{"amount":750,"amountPiastres":75000,"currency":"EGP"},
            "listTotal":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},
            "promo":{"code":"SUMMER25","discount":{"amount":250,"amountPiastres":25000,"currency":"EGP"}},
            "paid":{"amount":750,"amountPiastres":75000,"currency":"EGP"},"method":"test_cash"}}
            """.trimIndent()
    }
}
