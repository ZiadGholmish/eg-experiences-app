package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.PromoPreviewDto

/*
 * The checkout's promo code (MPC-M1): the field, its live preview and what `startPayment` sends. The figures shown are
 * always the server's (the hold's, a preview's, or the hold's price before its code); the app never takes a discount off
 * a total itself.
 */

/**
 * The promo code field on the checkout.
 *
 * [text] is as typed. [preview] is the server's last answer for a code (`previewPromoCode`), which counts only while it
 * is for the code now in the field ([applied]). [refusal] is why the code in the field cannot be used (a `PROMO_*`
 * reason from a preview, from the hold that refused it, or from a payment refused for it); [holdCodeRefusal] the same for
 * the code the hold itself is priced with (a payment refused for it: `PROMO_ALREADY_USED` once the paying account is
 * known). [holdCodeRemoved]: the person took the hold's code off, so paying sends a blank code and the hold's price
 * before it shows. [canPreview] is false for a hold reopened with no departure known (an older server's read, the hold
 * placed on another install or by an older version): a new code could not be shown priced there, so none is offered or
 * sent.
 */
internal data class CheckoutPromo(
    val open: Boolean = false,
    val text: String = "",
    val preview: PromoPreviewDto? = null,
    val checking: Boolean = false,
    val refusal: String? = null,
    val error: AppError? = null,
    val invalidShape: Boolean = false,
    val holdCodeRemoved: Boolean = false,
    val holdCodeRefusal: String? = null,
    val canPreview: Boolean = true,
) {
    /** The field's code as the server reads it: no surrounding spaces, upper case (codes are case-insensitive). */
    val code: String get() = text.trim().uppercase()

    /** 4–20 letters or digits (MPC rule): anything else is not worth a request. */
    val looksLikeCode: Boolean get() = PROMO_CODE_SHAPE.matches(code)

    /** The preview for the code in the field, when it applies. */
    val applied: PromoPreviewDto?
        get() = preview?.takeIf { it.applies && refusal == null && it.code.equals(code, ignoreCase = true) }

    /**
     * The hold's own code no longer prices it: taken off, or refused when paying (the paying account had used it up). Its
     * price before the code shows, and paying sends a blank code; a refusal is said on its row.
     */
    val holdCodeDropped: Boolean get() = holdCodeRemoved || holdCodeRefusal != null

    /**
     * A new code in the field that a preview has yet to answer (typing paused for less than the debounce, or the answer
     * not in): paying first prices it, so the person never pays a price they were not shown.
     */
    fun awaitsPreview(holdCode: String?): Boolean =
        canPreview && looksLikeCode && refusal == null && applied == null && !code.equals(holdCode, ignoreCase = true)

    /** A preview for exactly this code is in hand (applying or refused): asking again would say the same. */
    fun hasPreviewFor(code: String): Boolean = preview?.code.equals(code, ignoreCase = true)
}

/**
 * What the checkout shows and the pay button says: the server's [total], and when a code prices it, the [listTotal]
 * before it, the [code] and its [discount]. Never worked out on the phone.
 */
internal data class CheckoutPrice(
    val total: MoneyDto,
    val listTotal: MoneyDto? = null,
    val code: String? = null,
    val discount: MoneyDto? = null,
) {
    /** A code takes something off: the old total is struck through and the discount line shows. */
    val discounted: Boolean get() = code != null && discount != null && listTotal != null
}

/**
 * The price on show. A previewed code that applies wins (paying sends it, and the server prices the payment with it);
 * the hold's code taken off shows the hold's price before it (`listTotal`, the server's); otherwise the hold as priced.
 */
internal fun checkoutPrice(
    total: MoneyDto,
    holdListTotal: MoneyDto?,
    holdPromo: AppliedPromoDto?,
    promo: CheckoutPromo,
): CheckoutPrice {
    promo.applied?.let { return CheckoutPrice(it.total, it.listTotal, it.code, it.discount) }
    return when {
        holdPromo == null -> CheckoutPrice(total)
        promo.holdCodeDropped -> CheckoutPrice(holdListTotal ?: total)
        else -> CheckoutPrice(total, holdListTotal, holdPromo.code, holdPromo.discount)
    }
}

/**
 * `StartPaymentRequest.promoCode` (MPC-B1): a new code in the field only once a preview showed it applying (the money
 * rule: the amount charged is a price the app showed); a blank one when the hold's code was taken off or refused; left
 * out to keep the hold's own. A code refused, unanswered or not a code's shape is never sent.
 */
internal fun promoCodeToSend(
    holdPromo: AppliedPromoDto?,
    promo: CheckoutPromo,
): String? {
    val code = promo.code
    val newCode = promo.applied != null && !code.equals(holdPromo?.code, ignoreCase = true)
    return when {
        newCode -> code
        promo.holdCodeDropped && holdPromo != null -> ""
        else -> null
    }
}

/** The `PROMO_*` reason of a CONFLICT (code first, then the reason), else null. */
internal fun AppError.promoRefusal(): String? =
    (this as? AppError.Api)
        ?.takeIf { it.code == ApiErrorCodes.CONFLICT }
        ?.reason
        ?.takeIf { it in ApiErrorReasons.PROMO_REFUSALS }

/** CONFLICT `PRICE_CHANGED` (MPC-B1): the price moved between the check and the payment's start; nothing was charged. */
internal fun AppError.isPriceChanged(): Boolean =
    this is AppError.Api && code == ApiErrorCodes.CONFLICT && reason == ApiErrorReasons.PRICE_CHANGED

/**
 * A preview priced on a list total other than the hold's (the host changed the trip's price after the seats were held):
 * `startPayment` prices the code on the hold's own, so the preview's figures are not what would be charged.
 */
internal fun PromoPreviewDto.pricesOtherThan(holdListTotal: MoneyDto): Boolean =
    listTotal.exactPiastres != holdListTotal.exactPiastres || listTotal.currencyCode != holdListTotal.currencyCode

/** A preview that does not apply but names no reason (a server off contract): said as "this code can't be used". */
internal const val PROMO_REFUSAL_UNNAMED = "UNNAMED"

/** `PromoPreviewRequest.code` / `StartPaymentRequest.promoCode` `maxLength`: the field takes no more. */
internal const val PROMO_FIELD_MAX_LENGTH = 40

private val PROMO_CODE_SHAPE = Regex("^[A-Z0-9]{4,20}$")
