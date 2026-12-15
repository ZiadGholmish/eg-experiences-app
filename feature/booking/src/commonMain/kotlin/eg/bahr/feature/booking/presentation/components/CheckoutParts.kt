package eg.bahr.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import eg.bahr.core.common.result.AppError
import eg.bahr.core.designsystem.components.BahrBadge
import eg.bahr.core.designsystem.components.BahrFormField
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.theme.BahrBorder
import eg.bahr.core.designsystem.theme.BahrElevation
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.bahrShadow
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.account_name_invalid
import eg.bahr.core.localization.generated.resources.booking_guest_name
import eg.bahr.core.localization.generated.resources.booking_guest_phone
import eg.bahr.core.localization.generated.resources.booking_guest_phone_invalid
import eg.bahr.core.localization.generated.resources.booking_method_card
import eg.bahr.core.localization.generated.resources.booking_method_card_note
import eg.bahr.core.localization.generated.resources.booking_method_test
import eg.bahr.core.localization.generated.resources.booking_method_test_badge
import eg.bahr.core.localization.generated.resources.booking_method_test_note
import eg.bahr.core.localization.generated.resources.booking_method_vf
import eg.bahr.core.localization.generated.resources.booking_method_vf_note
import eg.bahr.core.localization.generated.resources.booking_pay_attempts_exhausted
import eg.bahr.core.localization.generated.resources.booking_pay_pickup_gone
import eg.bahr.core.localization.generated.resources.booking_pay_price_changed
import eg.bahr.core.localization.generated.resources.booking_pay_too_late
import eg.bahr.core.localization.generated.resources.booking_pay_with
import eg.bahr.core.localization.generated.resources.booking_payer_card_name
import eg.bahr.core.localization.generated.resources.booking_payer_card_note
import eg.bahr.core.localization.generated.resources.booking_payer_vf_number
import eg.bahr.core.localization.generated.resources.error_payment_declined
import eg.bahr.core.localization.localizedMessage
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.ApiErrorReasons
import eg.bahr.feature.booking.presentation.PayerForm
import eg.bahr.feature.booking.presentation.PaymentMethod
import org.jetbrains.compose.resources.stringResource

/*
 * The checkout's parts (HANDOFF screen 5, M3-M1): "Pay with", the two method rows, and the fields that go with the
 * picked method. Feature-internal: the held-seats screen is their only caller.
 */

/**
 * "Pay with", then one row per offered method ([methods], MV-M4: the server says which): the radio, a tinted icon disc
 * and the method's name over its note. Picked: `primaryContainer` ringed in `primary`, as a picked date row; otherwise
 * `surface` at `elevation.level1`. The disc tints are the prototype's: Vodafone Cash on `tertiaryContainer` in `error`
 * (the brand's red), card on `primaryContainer` in `primary`. Test cash (not in the prototype) is on
 * `secondaryContainer` in `secondary`, with a "Test" badge by its name: it moves no money.
 */
@Composable
internal fun PaymentMethods(
    methods: List<PaymentMethod>,
    selected: PaymentMethod,
    enabled: Boolean,
    onSelect: (PaymentMethod) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
        Text(text = stringResource(Res.string.booking_pay_with), style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
            // A bounded list (at most three): a plain loop, keyed so a method dropped by a read moves no state.
            methods.forEach { method ->
                key(method) {
                    MethodRow(
                        look = method.look(),
                        selected = selected == method,
                        enabled = enabled,
                        onSelect = { onSelect(method) },
                        testTag = method.testTag,
                    )
                }
            }
        }
    }
}

private class MethodLook(
    val name: String,
    val note: String,
    val icon: BahrIcons,
    val disc: Color,
    val tint: Color,
    /** A badge by the name: "Test" on test cash. */
    val badge: String? = null,
)

@Composable
private fun PaymentMethod.look(): MethodLook {
    val c = MaterialTheme.colorScheme
    return when (this) {
        PaymentMethod.VodafoneCash ->
            MethodLook(
                name = stringResource(Res.string.booking_method_vf),
                note = stringResource(Res.string.booking_method_vf_note),
                icon = BahrIcons.Smartphone,
                disc = c.tertiaryContainer,
                tint = c.error,
            )
        PaymentMethod.Card ->
            MethodLook(
                name = stringResource(Res.string.booking_method_card),
                note = stringResource(Res.string.booking_method_card_note),
                icon = BahrIcons.CreditCard,
                disc = c.primaryContainer,
                tint = c.primary,
            )
        PaymentMethod.TestCash ->
            MethodLook(
                name = stringResource(Res.string.booking_method_test),
                note = stringResource(Res.string.booking_method_test_note),
                icon = BahrIcons.Payments,
                disc = c.secondaryContainer,
                tint = c.secondary,
                badge = stringResource(Res.string.booking_method_test_badge),
            )
    }
}

private val PaymentMethod.testTag: String
    get() =
        when (this) {
            PaymentMethod.VodafoneCash -> METHOD_VF_TAG
            PaymentMethod.Card -> METHOD_CARD_TAG
            PaymentMethod.TestCash -> METHOD_TEST_CASH_TAG
        }

@Composable
private fun MethodRow(
    look: MethodLook,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    testTag: String,
) {
    val c = MaterialTheme.colorScheme
    val x = BahrTheme.colors
    val shape = BahrTheme.shapes.extraLarge
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (!selected) Modifier.bahrShadow(BahrElevation.Level1, shape, x) else Modifier)
                .clip(shape)
                .background(if (selected) c.primaryContainer else c.surface)
                .then(if (selected) Modifier.border(BahrBorder.selected, c.primary, shape) else Modifier)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                .testTag(testTag)
                .heightIn(min = BahrSpacing.minTouch)
                .padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Radio(selected = selected, open = true)
        Box(
            modifier = Modifier.size(BahrSize.methodDisc).clip(BahrTheme.shapes.full).background(look.disc),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative: the name beside it says which method this is.
            Icon(look.icon.filled(), contentDescription = null, tint = look.tint, modifier = Modifier.size(BahrSize.iconMedium))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
                Text(
                    text = look.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
                look.badge?.let { BahrBadge(props = BahrBadge.Props(text = it, tone = BahrBadge.Tone.Quaternary)) }
            }
            Text(text = look.note, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
    }
}

/**
 * The fields of the picked method: Vodafone Cash asks the full name and the Vodafone Cash number; card asks the name
 * on the card and a mobile number (the payment needs one; the card itself is typed on the provider's page, said under
 * the fields); test cash asks the full name and a mobile number (the server takes a payer for every method, MV-B2).
 * Numbers stay left to right. Their errors show once a pay tap found them wrong ([showErrors]).
 */
@Composable
internal fun PayerFields(
    method: PaymentMethod,
    payer: PayerForm,
    showErrors: Boolean,
    enabled: Boolean,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val card = method == PaymentMethod.Card
    val nameLabel =
        when (method) {
            PaymentMethod.Card -> Res.string.booking_payer_card_name
            PaymentMethod.VodafoneCash, PaymentMethod.TestCash -> Res.string.booking_guest_name
        }
    val phoneLabel =
        when (method) {
            PaymentMethod.VodafoneCash -> Res.string.booking_payer_vf_number
            PaymentMethod.Card, PaymentMethod.TestCash -> Res.string.booking_guest_phone
        }
    Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
        BahrFormField(
            props =
                BahrFormField.Props(
                    label = stringResource(nameLabel),
                    value = payer.name,
                    onValueChange = onNameChange,
                    enabled = enabled,
                    error = if (showErrors && !payer.nameValid) stringResource(Res.string.account_name_invalid) else null,
                    keyboard = BahrFormField.Keyboard.Name,
                    testTag = PAYER_NAME_TAG,
                ),
        )
        BahrFormField(
            props =
                BahrFormField.Props(
                    label = stringResource(phoneLabel),
                    value = payer.phone,
                    onValueChange = onPhoneChange,
                    enabled = enabled,
                    error = if (showErrors && !payer.phoneValid) stringResource(Res.string.booking_guest_phone_invalid) else null,
                    support = if (card) stringResource(Res.string.booking_payer_card_note) else null,
                    supportIsHelp = card,
                    leftToRight = true,
                    keyboard = BahrFormField.Keyboard.Phone,
                    imeAction = ImeAction.Done,
                    onImeAction = onDone,
                    testTag = PAYER_PHONE_TAG,
                ),
        )
    }
}

/**
 * Why the last try did not start or went through: the provider declined it (at its page, [declined], or when asked
 * to start), too little time was left, or any other failure in its localised words. Announced as it appears.
 */
@Composable
internal fun PaymentProblem(
    error: AppError?,
    declined: Boolean,
    attemptsExhausted: Boolean = false,
) {
    val text =
        when {
            // Known from the refusal or from a HELD read without methods: said the same way either way.
            attemptsExhausted -> stringResource(Res.string.booking_pay_attempts_exhausted)
            error is AppError.Api && error.code == ApiErrorCodes.HOLD_EXPIRED -> stringResource(Res.string.booking_pay_too_late)
            error is AppError.Api && error.reason == ApiErrorReasons.PICKUP_UNKNOWN -> stringResource(Res.string.booking_pay_pickup_gone)
            // MPC-M1: the price moved before the payment started; nothing was charged, the total above is read again.
            error is AppError.Api && error.reason == ApiErrorReasons.PRICE_CHANGED -> stringResource(Res.string.booking_pay_price_changed)
            error != null -> error.localizedMessage()
            declined -> stringResource(Res.string.error_payment_declined)
            else -> return
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BahrTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(BahrSpacing.md)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(PAYMENT_PROBLEM_TAG),
    )
}

/** For tests. */
internal const val METHOD_VF_TAG = "checkout_method_vf"
internal const val METHOD_CARD_TAG = "checkout_method_card"
internal const val METHOD_TEST_CASH_TAG = "checkout_method_test_cash"
internal const val PAYER_NAME_TAG = "checkout_payer_name"
internal const val PAYER_PHONE_TAG = "checkout_payer_phone"
internal const val PAYMENT_PROBLEM_TAG = "checkout_payment_problem"
