package eg.seero.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The one response envelope for the `/api/v1` contract.
 *
 * Mirrors the `*Envelope` and `ApiError` schemas in `../docs/api/openapi.yaml`.
 * `success` is read instead of the HTTP status on purpose — the backend's own
 * comment says it exists so the KMP client does not have to reason about status
 * handling that differs per platform.
 */
@Serializable
@PublishedApi
internal data class ApiEnvelope<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ApiErrorDto? = null,
)

@Serializable
@PublishedApi
internal data class ApiErrorDto(
    val code: String,
    val message: String? = null,
    val violations: List<FieldViolationDto>? = null,
    /** openapi `ApiError.reason` (since MA-B9): finer than [code] on a few failures. */
    val reason: String? = null,
    /** openapi `ApiError.retryAfter` (since M3-B13): whole seconds until the same request can succeed. */
    val retryAfter: Long? = null,
    /** openapi `ApiError.storeUrl` (since MU-B1, on UPGRADE_REQUIRED only): the store page to update from. */
    val storeUrl: String? = null,
)

@Serializable
@PublishedApi
internal data class FieldViolationDto(
    val field: String,
    val message: String,
)

/**
 * A page of results.
 *
 * Deliberately not Spring's `Page` shape — see the backend's `PageResponse`.
 */
@Serializable
data class PageDto<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalItems: Long = 0,
    val totalPages: Int = 0,
) {
    val hasMore: Boolean get() = page + 1 < totalPages
}

/**
 * The contract's `Money`: an amount with its currency, never a bare number.
 *
 * A number without a currency forces each client to assume one; phase 1 is EGP-only, and carrying
 * the currency is what makes a second one a feature rather than a bug. [amountPiastres] is the exact
 * amount (M3-B3b, `int64` piastres, 1/100 EGP); [amount] is the same value rounded half up to whole
 * pounds, kept for older apps, and the only figure a server before M3-B3b sends ([amountPiastres] is
 * then null). The client never does money arithmetic — totals, refunds and commission come from the
 * server — so this is only ever formatted, by the piastre overload of `SeeroFormat.money` (M3-M15),
 * and compared through [exactPiastres].
 */
@Serializable
data class MoneyDto(
    val amount: Long,
    @SerialName("currency") val currencyCode: String,
    val amountPiastres: Long? = null,
) {
    /**
     * The exact amount in piastres, for comparing two amounts (is a refund more than nothing, which pin is the
     * cheapest): [amountPiastres], else the whole pounds of an older server in piastres. Not serialized (no backing
     * field). Comparing [amount] instead would call 0.40 EGP nothing and tie 450.40 with 450.
     */
    val exactPiastres: Long get() = amountPiastres ?: (amount * PIASTRES_PER_POUND)
}

// Top level, not a private companion: the serializer plugin owns MoneyDto's companion (`MoneyDto.serializer()`).
private const val PIASTRES_PER_POUND = 100L
