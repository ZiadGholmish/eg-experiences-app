package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.promo_applied
import eg.seero.core.localization.generated.resources.promo_apply
import eg.seero.core.localization.generated.resources.promo_checking
import eg.seero.core.localization.generated.resources.promo_clear_to_pay
import eg.seero.core.localization.generated.resources.promo_discount
import eg.seero.core.localization.generated.resources.promo_have_code
import eg.seero.core.localization.generated.resources.promo_invalid_shape
import eg.seero.core.localization.generated.resources.promo_label
import eg.seero.core.localization.generated.resources.promo_minus
import eg.seero.core.localization.generated.resources.promo_not_here
import eg.seero.core.localization.generated.resources.promo_price_moved
import eg.seero.core.localization.generated.resources.promo_refused_already_used
import eg.seero.core.localization.generated.resources.promo_refused_exhausted
import eg.seero.core.localization.generated.resources.promo_refused_expired
import eg.seero.core.localization.generated.resources.promo_refused_generic
import eg.seero.core.localization.generated.resources.promo_refused_not_applicable
import eg.seero.core.localization.generated.resources.promo_refused_not_started
import eg.seero.core.localization.generated.resources.promo_refused_paused
import eg.seero.core.localization.generated.resources.promo_refused_unknown
import eg.seero.core.localization.generated.resources.promo_remove
import eg.seero.core.localization.generated.resources.promo_was
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.presentation.CheckoutPromo
import org.jetbrains.compose.resources.stringResource

/*
 * The checkout's promo code (MPC-M1). No design for it in the handoff: it sits under the total as the prototype's
 * secondary rows do, a quiet text button until used (coral stays the pay button's). Feature-internal: the held-seats
 * screen is its only caller (the ticket's discount row is its own).
 */

/** What the promo section can do; one instance per screen, so the section skips the countdown's ticks. */
internal class PromoActions(
    val onOpen: () -> Unit,
    val onTextChange: (String) -> Unit,
    val onApply: () -> Unit,
    val onClear: () -> Unit,
    val onRemoveHoldCode: () -> Unit,
)

/**
 * The hold's own code ("SUMMER25 applied: you save 90 EGP", with Remove) while it prices the hold; otherwise "Have a
 * promo code?", which opens the field. The field is Latin letters and digits, left to right inside Arabic; under it, as
 * it goes: checking, the refusal's reason, or the saving once a preview applies. A hold that cannot be previewed (reopened
 * with no departure known: an older server, the hold placed on another install) offers no field, and says so: a code
 * there could not be shown priced before paying. [enabled] is false while a payment starts or the screen leaves.
 *
 * [holdCodeRemovable] (MPC-M1 review #8): Remove only when the hold's price before its code is known (`listTotal`, on
 * contract whenever a code is): without it the price shown after removing would be the discounted one while the server
 * charged the full one, so the row offers no Remove (fails closed).
 */
@Composable
internal fun PromoSection(
    promo: CheckoutPromo,
    holdPromo: AppliedPromoDto?,
    holdCodeRemovable: Boolean,
    enabled: Boolean,
    actions: PromoActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm), modifier = Modifier.fillMaxWidth()) {
        // Refused when paying, the row stays to say why (with Remove); the price is already the one before it.
        if (holdPromo != null && !promo.holdCodeRemoved) {
            HoldCodeRow(holdPromo, promo.holdCodeRefusal, enabled, actions.onRemoveHoldCode.takeIf { holdCodeRemovable })
        }
        val fieldShown = promo.open || promo.text.isNotEmpty()
        when {
            !promo.canPreview ->
                Text(
                    text = stringResource(Res.string.promo_not_here),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(PROMO_NOT_HERE_TAG),
                )
            fieldShown -> PromoField(promo, enabled, actions)
            holdPromo == null || promo.holdCodeRemoved ->
                TextButton(onClick = actions.onOpen, enabled = enabled, modifier = Modifier.testTag(PROMO_OPEN_TAG)) {
                    Icon(
                        SeeroIcons.Sell.outlined(),
                        // The label says it.
                        contentDescription = null,
                        modifier = Modifier.size(SeeroSize.iconMedium),
                    )
                    Text(
                        text = stringResource(Res.string.promo_have_code),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = SeeroSpacing.sm),
                    )
                }
        }
    }
}

@Composable
private fun HoldCodeRow(
    holdPromo: AppliedPromoDto,
    refusal: String?,
    enabled: Boolean,
    onRemove: (() -> Unit)?,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        Icon(SeeroIcons.Sell.filled(), contentDescription = null, tint = c.primary, modifier = Modifier.size(SeeroSize.iconMedium))
        Text(
            text = refusal?.let { promoRefusalText(it) } ?: appliedText(holdPromo.code, holdPromo.discount),
            style = MaterialTheme.typography.bodyMedium,
            color = if (refusal != null) c.error else c.onSurface,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag(PROMO_HOLD_CODE_TAG),
        )
        if (onRemove != null) {
            TextButton(onClick = onRemove, enabled = enabled, modifier = Modifier.testTag(PROMO_REMOVE_TAG)) {
                Text(stringResource(Res.string.promo_remove), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun PromoField(
    promo: CheckoutPromo,
    enabled: Boolean,
    actions: PromoActions,
) {
    val applied = promo.applied
    val error =
        when {
            promo.refusal != null -> promoRefusalText(promo.refusal)
            promo.invalidShape -> stringResource(Res.string.promo_invalid_shape)
            promo.error != null -> promo.error.localizedMessage()
            else -> null
        }
    val support =
        when {
            promo.checking -> stringResource(Res.string.promo_checking)
            applied != null -> appliedText(applied.code, applied.discount)
            else -> null
        }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            SeeroFormField(
                modifier = Modifier.weight(1f),
                props =
                    SeeroFormField.Props(
                        label = stringResource(Res.string.promo_label),
                        value = promo.text,
                        onValueChange = actions.onTextChange,
                        enabled = enabled,
                        error = error,
                        support = support,
                        leftToRight = true,
                        keyboard = SeeroFormField.Keyboard.Code,
                        imeAction = ImeAction.Done,
                        onImeAction = actions.onApply,
                        testTag = PROMO_FIELD_TAG,
                    ),
            )
            // Apply until a code applies; then the way to take it off again.
            if (applied != null) {
                TextButton(onClick = actions.onClear, enabled = enabled, modifier = Modifier.testTag(PROMO_CLEAR_TAG)) {
                    Text(stringResource(Res.string.promo_remove), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                TextButton(
                    onClick = actions.onApply,
                    enabled = enabled && promo.text.isNotBlank() && !promo.checking,
                    modifier = Modifier.testTag(PROMO_APPLY_TAG),
                ) {
                    Text(stringResource(Res.string.promo_apply), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        // Review #4: a code that could not be checked (no connection, too many tries) holds up Pay until it is; say how
        // to go on without it.
        if (promo.error != null && applied == null) {
            Text(
                text = stringResource(Res.string.promo_clear_to_pay),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(PROMO_CLEAR_TO_PAY_TAG),
            )
        }
    }
}

/** "SUMMER25 applied: you save 90 EGP": the code left to right inside Arabic, the server's discount. */
@Composable
private fun appliedText(
    code: String,
    discount: MoneyDto,
): String = stringResource(Res.string.promo_applied, SeeroFormat.ltr(code), money(discount))

/** A `PROMO_*` reason in words; one this build does not know is "this code can't be used". */
@Composable
internal fun promoRefusalText(reason: String): String =
    stringResource(
        when (reason) {
            ApiErrorReasons.PROMO_UNKNOWN -> Res.string.promo_refused_unknown
            ApiErrorReasons.PROMO_EXPIRED -> Res.string.promo_refused_expired
            ApiErrorReasons.PROMO_NOT_STARTED -> Res.string.promo_refused_not_started
            ApiErrorReasons.PROMO_PAUSED -> Res.string.promo_refused_paused
            ApiErrorReasons.PROMO_EXHAUSTED -> Res.string.promo_refused_exhausted
            ApiErrorReasons.PROMO_NOT_APPLICABLE -> Res.string.promo_refused_not_applicable
            ApiErrorReasons.PROMO_ALREADY_USED -> Res.string.promo_refused_already_used
            // Not the server's: a preview priced on another list total than the hold's (review #2).
            ApiErrorReasons.PRICE_CHANGED -> Res.string.promo_price_moved
            else -> Res.string.promo_refused_generic
        },
    )

/**
 * "Discount (SUMMER25)  −90 EGP": the line a code adds to a price panel ("خصم (SUMMER25)  90 ج.م" in Arabic).
 */
@Composable
internal fun DiscountRow(
    code: String,
    discount: MoneyDto,
) {
    Row(modifier = Modifier.fillMaxWidth().testTag(PROMO_DISCOUNT_TAG), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(Res.string.promo_discount, SeeroFormat.ltr(code)),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = discountText(discount),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * "−90 EGP" in English. Arabic shows the amount without a sign (where a minus lands in a right-to-left line is
 * ambiguous); the line's label says it is a discount.
 */
@Composable
private fun discountText(discount: MoneyDto): String = stringResource(Res.string.promo_minus, money(discount))

/** The total before a code, struck through beside the one to pay; read out as "Was 1,000 EGP". */
@Composable
internal fun StruckTotal(listTotal: MoneyDto) {
    val was = money(listTotal)
    val description = stringResource(Res.string.promo_was, was)
    Text(
        text = was,
        style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { contentDescription = description }.testTag(PROMO_WAS_TAG),
    )
}

@Composable
private fun money(value: MoneyDto): String =
    SeeroFormat.money(value.amount, value.amountPiastres, value.currencyCode, SeeroTheme.locale.isArabic)

/** For tests. */
internal const val PROMO_OPEN_TAG = "checkout_promo_open"
internal const val PROMO_FIELD_TAG = "checkout_promo_field"
internal const val PROMO_APPLY_TAG = "checkout_promo_apply"
internal const val PROMO_CLEAR_TAG = "checkout_promo_clear"
internal const val PROMO_REMOVE_TAG = "checkout_promo_remove"
internal const val PROMO_HOLD_CODE_TAG = "checkout_promo_hold_code"
internal const val PROMO_DISCOUNT_TAG = "checkout_promo_discount"
internal const val PROMO_WAS_TAG = "checkout_promo_was"
internal const val PROMO_NOT_HERE_TAG = "checkout_promo_not_here"
internal const val PROMO_CLEAR_TO_PAY_TAG = "checkout_promo_clear_to_pay"
