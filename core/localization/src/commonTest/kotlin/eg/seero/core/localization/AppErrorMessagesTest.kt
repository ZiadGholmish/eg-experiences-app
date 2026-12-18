package eg.seero.core.localization

import eg.seero.core.common.result.AppError
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.error_departure_not_open
import eg.seero.core.localization.generated.resources.error_generic
import eg.seero.core.localization.generated.resources.error_hold_blocked
import eg.seero.core.localization.generated.resources.error_hold_expired
import eg.seero.core.localization.generated.resources.error_network
import eg.seero.core.localization.generated.resources.error_no_seats_available
import eg.seero.core.localization.generated.resources.error_payment_declined
import eg.seero.core.localization.generated.resources.error_rate_limited
import eg.seero.core.localization.generated.resources.error_timeout
import eg.seero.core.localization.generated.resources.error_validation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppErrorMessagesTest {
    private fun api(
        code: String,
        message: String? = "server text the user must never see",
    ) = AppError.Api(code = code, message = message, httpStatus = 409)

    @Test
    fun `transport failures have their own copy`() {
        assertEquals(Res.string.error_network, AppError.Network.messageRes())
        assertEquals(Res.string.error_timeout, AppError.Timeout.messageRes())
    }

    @Test
    fun `mapped codes branch on the code and ignore the message`() {
        assertEquals(Res.string.error_no_seats_available, api("NO_SEATS_AVAILABLE").messageRes())
        assertEquals(Res.string.error_hold_expired, api("HOLD_EXPIRED", message = null).messageRes())
        assertEquals(Res.string.error_departure_not_open, api("DEPARTURE_NOT_OPEN").messageRes())
        assertEquals(Res.string.error_validation, api("VALIDATION_FAILED").messageRes())
        assertEquals(Res.string.error_rate_limited, api("RATE_LIMITED").messageRes())
        assertEquals(Res.string.error_payment_declined, api("PAYMENT_DECLINED").messageRes())
        assertEquals(Res.string.error_hold_blocked, api("HOLD_BLOCKED").messageRes())
    }

    @Test
    fun `an unmapped code and non-api failures fall back to the generic copy`() {
        assertEquals(Res.string.error_generic, api("SOMETHING_NEW").messageRes())
        assertEquals(Res.string.error_generic, AppError.Serialization("bad json").messageRes())
        assertEquals(Res.string.error_generic, AppError.Unknown(null).messageRes())
    }

    /** M6-M4: only a dead network gets the no-connection picture; a 503 or a timeout keep the plain error. */
    @Test
    fun `only a network failure counts as offline`() {
        assertTrue(AppError.Network.isOffline)
        assertFalse(AppError.Timeout.isOffline)
        assertFalse(AppError.Api(code = "INTERNAL_ERROR", message = null, httpStatus = 503).isOffline)
        assertFalse(api("NO_SEATS_AVAILABLE").isOffline)
        assertFalse(AppError.Serialization("bad json").isOffline)
        assertFalse(AppError.Unknown("connection reset").isOffline)
    }
}
