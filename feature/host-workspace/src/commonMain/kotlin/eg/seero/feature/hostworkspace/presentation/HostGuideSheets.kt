package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.catalog.presentation.components.InitialAvatar
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.currentAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_cancel
import eg.seero.core.localization.generated.resources.host_guide_day_rate
import eg.seero.core.localization.generated.resources.host_guide_price
import eg.seero.core.localization.generated.resources.host_guide_rating_new
import eg.seero.core.localization.generated.resources.host_guide_rating_summary
import eg.seero.core.localization.generated.resources.host_guides_already_on_date
import eg.seero.core.localization.generated.resources.host_guides_ask_title
import eg.seero.core.localization.generated.resources.host_guides_choose
import eg.seero.core.localization.generated.resources.host_guides_choose_another
import eg.seero.core.localization.generated.resources.host_guides_fee_hint
import eg.seero.core.localization.generated.resources.host_guides_fee_invalid
import eg.seero.core.localization.generated.resources.host_guides_fee_label
import eg.seero.core.localization.generated.resources.host_guides_note
import eg.seero.core.localization.generated.resources.host_guides_own_intro
import eg.seero.core.localization.generated.resources.host_guides_pay_through
import eg.seero.core.localization.generated.resources.host_guides_pay_through_off
import eg.seero.core.localization.generated.resources.host_guides_pay_through_on
import eg.seero.core.localization.generated.resources.host_guides_rate_body
import eg.seero.core.localization.generated.resources.host_guides_rate_send
import eg.seero.core.localization.generated.resources.host_guides_rate_title
import eg.seero.core.localization.generated.resources.host_guides_remove_confirm
import eg.seero.core.localization.generated.resources.host_guides_remove_message
import eg.seero.core.localization.generated.resources.host_guides_remove_title
import eg.seero.core.localization.generated.resources.host_guides_report_body
import eg.seero.core.localization.generated.resources.host_guides_report_late_leave
import eg.seero.core.localization.generated.resources.host_guides_report_note
import eg.seero.core.localization.generated.resources.host_guides_report_reason_behaviour
import eg.seero.core.localization.generated.resources.host_guides_report_reason_late
import eg.seero.core.localization.generated.resources.host_guides_report_reason_no_show
import eg.seero.core.localization.generated.resources.host_guides_report_reason_other
import eg.seero.core.localization.generated.resources.host_guides_report_reason_safety
import eg.seero.core.localization.generated.resources.host_guides_report_send
import eg.seero.core.localization.generated.resources.host_guides_report_title
import eg.seero.core.localization.generated.resources.host_guides_search_hint
import eg.seero.core.localization.generated.resources.host_guides_search_invalid
import eg.seero.core.localization.generated.resources.host_guides_search_label
import eg.seero.core.localization.generated.resources.host_guides_search_no_match
import eg.seero.core.localization.generated.resources.host_guides_search_required
import eg.seero.core.localization.generated.resources.host_guides_search_submit
import eg.seero.core.localization.generated.resources.host_guides_seero_confirm
import eg.seero.core.localization.generated.resources.host_guides_seero_intro
import eg.seero.core.localization.generated.resources.host_guides_seero_none
import eg.seero.core.localization.generated.resources.host_guides_seero_not_open
import eg.seero.core.localization.generated.resources.host_guides_send_own
import eg.seero.core.localization.generated.resources.host_guides_send_seero
import eg.seero.core.localization.generated.resources.host_guides_star
import eg.seero.core.localization.generated.resources.host_guides_tab_own
import eg.seero.core.localization.generated.resources.host_guides_tab_seero
import eg.seero.core.localization.generated.resources.host_guides_yours
import eg.seero.core.localization.generated.resources.note_counter
import eg.seero.core.localization.generated.resources.note_too_long
import eg.seero.feature.hostworkspace.model.GuideReportReason
import eg.seero.feature.hostworkspace.model.HostGuideDto
import eg.seero.feature.hostworkspace.model.SeeroGuideOfferDto
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal class AskGuideActions(
    val onTab: (AskTab) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSearch: () -> Unit = {},
    /** A guide picked; true when found by the search (its code is then sent with the ask). */
    val onPickOwn: (HostGuideDto, Boolean) -> Unit = { _, _ -> },
    val onUnpickOwn: () -> Unit = {},
    val onFee: (String) -> Unit = {},
    val onPaidThroughSeero: (Boolean) -> Unit = {},
    val onAskOwn: () -> Unit = {},
    val onPickOffer: (SeeroGuideOfferDto) -> Unit = {},
    val onUnpickOffer: () -> Unit = {},
    val onAskSeero: () -> Unit = {},
    val onRetryOffers: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * "Ask a guide for <date>" (HG-M1): two tabs. *Your own guide*: find them by the invite code or mobile number they gave
 * (looked up only on "Find guide"), or pick one asked before, then an optional fee and whether Seero pays it. *Seero
 * guides*: the approved guides free on the date with the price for it and their rating; the host picks one and confirms
 * at that price. [onDate]: the guides pending or accepted on the date, not offered again (GUIDE_ALREADY_ASSIGNED).
 */
@Composable
internal fun AskGuideSheet(
    sheet: AskSheet,
    dayLabel: String,
    onDate: Set<String>,
    actions: AskGuideActions,
    inSheet: Boolean = true,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    val primary =
        when {
            sheet.tab == AskTab.Own && sheet.pick != null ->
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_guides_send_own, sheet.pick.guide.name),
                    onClick = actions.onAskOwn,
                    loading = sheet.asking,
                    testTag = ASK_OWN_SEND_TAG,
                )
            sheet.tab == AskTab.Seero && sheet.offer != null ->
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_guides_send_seero, money(sheet.offer.price, arabic)),
                    onClick = actions.onAskSeero,
                    loading = sheet.asking,
                    testTag = ASK_SEERO_SEND_TAG,
                )
            else -> null
        }
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_guides_ask_title, dayLabel),
            onDismiss = actions.onDismiss,
            actions = listOfNotNull(primary),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !sheet.asking),
            dismissible = !sheet.asking,
        )
    HostSheet(inSheet, props) {
        val choosing = sheet.pick == null && sheet.offer == null
        if (choosing) AskTabs(sheet, actions)
        when (sheet.tab) {
            AskTab.Own ->
                if (sheet.pick == null) {
                    OwnSearch(sheet, onDate, actions)
                } else {
                    OwnDetails(sheet, sheet.pick.guide, actions)
                }
            AskTab.Seero ->
                if (sheet.offer == null) {
                    SeeroList(sheet, arabic, actions)
                } else {
                    SeeroConfirm(sheet, sheet.offer, arabic, actions)
                }
        }
    }
}

@Composable
private fun AskTabs(
    sheet: AskSheet,
    actions: AskGuideActions,
) {
    val tabs = listOf(AskTab.Own to Res.string.host_guides_tab_own, AskTab.Seero to Res.string.host_guides_tab_seero)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, (tab, label) ->
            SegmentedButton(
                selected = sheet.tab == tab,
                onClick = { actions.onTab(tab) },
                enabled = !sheet.asking,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(askTabTag(tab)),
            ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun ColumnScope.OwnSearch(
    sheet: AskSheet,
    onDate: Set<String>,
    actions: AskGuideActions,
) {
    SheetLine(stringResource(Res.string.host_guides_own_intro))
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_guides_search_label),
                value = sheet.query,
                onValueChange = actions.onQuery,
                enabled = !sheet.searching,
                leadingIcon = SeeroIcons.Search,
                support = stringResource(Res.string.host_guides_search_hint),
                supportIsHelp = true,
                error =
                    when (sheet.queryProblem) {
                        GuideQueryProblem.Required -> stringResource(Res.string.host_guides_search_required)
                        GuideQueryProblem.Invalid -> stringResource(Res.string.host_guides_search_invalid)
                        null -> null
                    },
                // A code and a number both read left to right inside Arabic.
                leftToRight = true,
                keyboard = SeeroFormField.Keyboard.Code,
                imeAction = ImeAction.Search,
                onImeAction = actions.onSearch,
                testTag = ASK_SEARCH_FIELD_TAG,
            ),
    )
    HostOutlinedButton(
        text = stringResource(Res.string.host_guides_search_submit),
        onClick = actions.onSearch,
        enabled = !sheet.searching,
        leadingIcon = SeeroIcons.Search,
        modifier = Modifier.testTag(ASK_SEARCH_TAG),
    )
    if (sheet.searching) Progress()
    sheet.problem?.let { SheetProblem(guideProblemText(it)) }
    sheet.found?.let { found ->
        if (found.isEmpty()) {
            SheetLine(stringResource(Res.string.host_guides_search_no_match))
        } else {
            found.forEach { guide -> OwnChoice(guide, guide.id in onDate, byCode = true, actions) }
        }
    }
    val yours = sheet.yourGuides.orEmpty().filterNot { mine -> sheet.found.orEmpty().any { it.id == mine.id } }
    if (yours.isNotEmpty()) {
        Text(
            stringResource(Res.string.host_guides_yours),
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
            modifier = Modifier.padding(top = SeeroSpacing.sm).semantics { heading() },
        )
        yours.forEach { guide -> OwnChoice(guide, guide.id in onDate, byCode = false, actions) }
    }
}

@Composable
private fun OwnChoice(
    guide: HostGuideDto,
    already: Boolean,
    byCode: Boolean,
    actions: AskGuideActions,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    GuideIdentity(name = guide.name, line = guideLine(guide.city, guide.languages, arabic), photo = guide.photo?.url) {
        if (already) {
            Text(
                stringResource(Res.string.host_guides_already_on_date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            ChooseButton(ownChoiceTag(guide.id)) { actions.onPickOwn(guide, byCode) }
        }
    }
}

@Composable
private fun ColumnScope.OwnDetails(
    sheet: AskSheet,
    guide: HostGuideDto,
    actions: AskGuideActions,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    GuideIdentity(name = guide.name, line = guideLine(guide.city, guide.languages, arabic), photo = guide.photo?.url) {}
    ChangeGuide(enabled = !sheet.asking, onClick = actions.onUnpickOwn)
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_guides_fee_label),
                value = sheet.fee,
                onValueChange = actions.onFee,
                enabled = !sheet.asking,
                leadingIcon = SeeroIcons.Payments,
                support = stringResource(Res.string.host_guides_fee_hint),
                supportIsHelp = true,
                error = if (sheet.feeInvalid && sheet.problem == null) stringResource(Res.string.host_guides_fee_invalid) else null,
                leftToRight = true,
                // Pounds with up to two decimals ("450.50"): a keyboard with a decimal mark on both platforms.
                keyboard = SeeroFormField.Keyboard.Decimal,
                imeAction = ImeAction.Done,
                testTag = ASK_FEE_TAG,
            ),
    )
    val hasFee = sheet.fee.isNotBlank()
    // Only with a fee: without one nothing is paid, through Seero or otherwise.
    if (hasFee) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SeeroSize.touchTarget)
                    .toggleable(
                        value = sheet.paidThroughSeero,
                        enabled = !sheet.asking,
                        role = Role.Switch,
                        onValueChange = actions.onPaidThroughSeero,
                    ).testTag(ASK_PAY_THROUGH_TAG),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    stringResource(Res.string.host_guides_pay_through),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(
                        if (sheet.paidThroughSeero) Res.string.host_guides_pay_through_on else Res.string.host_guides_pay_through_off,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = sheet.paidThroughSeero, onCheckedChange = null, enabled = !sheet.asking)
        }
    }
    sheet.problem?.let { SheetProblem(guideProblemText(it)) }
}

@Composable
private fun ColumnScope.SeeroList(
    sheet: AskSheet,
    arabic: Boolean,
    actions: AskGuideActions,
) {
    SheetLine(stringResource(Res.string.host_guides_seero_intro))
    sheet.problem?.let { SheetProblem(guideProblemText(it)) }
    when (val offers = sheet.offers) {
        OffersLoad.Loading -> Progress()
        OffersLoad.NotOpen -> SheetLine(stringResource(Res.string.host_guides_seero_not_open))
        is OffersLoad.Failed -> {
            SheetProblem(guideProblemText(offers.problem))
            TextButton(onClick = actions.onRetryOffers, modifier = Modifier.heightIn(min = SeeroSize.touchTarget)) {
                Text(
                    stringResource(Res.string.action_retry),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        is OffersLoad.Loaded ->
            if (offers.offers.isEmpty()) {
                SheetLine(stringResource(Res.string.host_guides_seero_none))
            } else {
                offers.offers.forEach { offer ->
                    OfferIdentity(offer, arabic) { ChooseButton(offerChoiceTag(offer.guide.id)) { actions.onPickOffer(offer) } }
                }
            }
    }
}

@Composable
private fun ColumnScope.SeeroConfirm(
    sheet: AskSheet,
    offer: SeeroGuideOfferDto,
    arabic: Boolean,
    actions: AskGuideActions,
) {
    OfferIdentity(offer, arabic) {}
    ChangeGuide(enabled = !sheet.asking, onClick = actions.onUnpickOffer)
    SheetLine(stringResource(Res.string.host_guides_seero_confirm, offer.guide.name, money(offer.price, arabic)))
    sheet.problem?.let { SheetProblem(guideProblemText(it)) }
}

/** A Seero guide with the price for the date and the day rate behind it, both the server's (rule 7), and the rating. */
@Composable
private fun OfferIdentity(
    offer: SeeroGuideOfferDto,
    arabic: Boolean,
    trailing: @Composable () -> Unit,
) {
    val guide = offer.guide
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        GuideIdentity(
            name = guide.name,
            line = guideLine(guide.city, guide.languages, arabic),
            photo = guide.photo?.url,
            trailing = trailing,
        )
        Column(
            Modifier.padding(start = SeeroSize.avatarSmall + SeeroSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        ) {
            Text(
                stringResource(Res.string.host_guide_price, money(offer.price, arabic)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                pluralStringResource(Res.plurals.host_guide_day_rate, offer.days, money(offer.dayRate, arabic), offer.days),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                offer.rating.average?.let {
                    stringResource(
                        Res.string.host_guide_rating_summary,
                        SeeroFormat.ltr(SeeroFormat.rating(it)),
                        offer.rating.count,
                    )
                }
                    ?: stringResource(Res.string.host_guide_rating_new),
                style = MaterialTheme.typography.bodySmall,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
    }
}

@Composable
private fun GuideIdentity(
    name: String,
    line: String,
    photo: String?,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        InitialAvatar(name = name, tint = Tint.Teal, size = SeeroSize.avatarSmall, image = photo)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
private fun ChooseButton(
    tag: String,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(tag)) {
        Text(
            stringResource(Res.string.host_guides_choose),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ChangeGuide(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(ASK_CHANGE_TAG)) {
        Text(
            stringResource(Res.string.host_guides_choose_another),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun Progress() {
    Row(Modifier.fillMaxWidth().padding(vertical = SeeroSpacing.md), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

// ---------- remove ----------

/** Remove asks first (the web's confirm): the guide loses the date at once. */
@Composable
internal fun RemoveGuideSheet(
    removal: RemoveConfirm,
    dayLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_guides_remove_title),
            onDismiss = onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_guides_remove_confirm),
                        style = SeeroBottomSheet.Action.Style.Destructive,
                        onClick = onConfirm,
                        loading = removal.sending,
                        testTag = REMOVE_CONFIRM_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = onDismiss, enabled = !removal.sending),
            dismissible = !removal.sending,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(Res.string.host_guides_remove_message, removal.assignment.guide.name, dayLabel))
    }
}

// ---------- rate ----------

internal class RateGuideActions(
    val onStars: (Int) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** 1–5 stars and an optional note only the host sees (MGP-B1); changeable for 7 days. */
@Composable
internal fun RateGuideSheet(
    form: RatingForm,
    actions: RateGuideActions,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_guides_rate_title, form.name),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_guides_rate_send),
                        onClick = actions.onSend,
                        loading = form.sending,
                        enabled = form.canSend,
                        testTag = RATE_SEND_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !form.sending),
            dismissible = !form.sending,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(Res.string.host_guides_rate_body, form.name))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.Center) {
            for (n in 1..RatingForm.MAX_STARS) {
                val label = stringResource(Res.string.host_guides_star, n)
                // One choice of five: read as radio buttons ("4 stars, selected"), like the report's reasons.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(SeeroSize.touchTarget)
                            .selectable(
                                selected = form.stars == n,
                                enabled = !form.sending,
                                role = Role.RadioButton,
                                onClick = { actions.onStars(n) },
                            ).semantics { contentDescription = label }
                            .testTag(starTag(n)),
                ) {
                    Icon(
                        if (n <= form.stars) SeeroIcons.Star.filled() else SeeroIcons.Star.outlined(),
                        contentDescription = null,
                        tint = if (n <= form.stars) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(SeeroSize.iconNav),
                    )
                }
            }
        }
        NoteField(
            form.note,
            form.noteLength,
            RatingForm.NOTE_MAX,
            form.noteTooLong,
            !form.sending,
            Res.string.host_guides_note,
            actions.onNote,
            RATE_NOTE_TAG,
        )
        form.problem?.let { SheetProblem(guideProblemText(it)) }
    }
}

// ---------- report ----------

internal class ReportGuideActions(
    val onReason: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** MGV-B1: a reason and an optional note, read by staff only; the guide is never told who reported. */
@Composable
internal fun ReportGuideSheet(
    form: ReportForm,
    actions: ReportGuideActions,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_guides_report_title, form.name),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_guides_report_send),
                        onClick = actions.onSend,
                        loading = form.sending,
                        enabled = form.canSend,
                        testTag = REPORT_SEND_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !form.sending),
            dismissible = !form.sending,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(Res.string.host_guides_report_body))
        if (form.reasons == GuideReportReason.LATE_LEAVE) SheetLine(stringResource(Res.string.host_guides_report_late_leave))
        val c = MaterialTheme.colorScheme
        Column(Modifier.selectableGroup()) {
            form.reasons.forEach { reason ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = SeeroSize.touchTarget)
                            .selectable(
                                selected = form.reason == reason,
                                enabled = !form.sending,
                                role = Role.RadioButton,
                                onClick = { actions.onReason(reason) },
                            ).testTag(reasonTag(reason)),
                ) {
                    RadioButton(
                        selected = form.reason == reason,
                        onClick = null,
                        enabled = !form.sending,
                        colors = RadioButtonDefaults.colors(selectedColor = c.primary),
                    )
                    Text(reasonText(reason), style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
                }
            }
        }
        NoteField(
            form.note,
            form.noteLength,
            ReportForm.NOTE_MAX,
            form.noteTooLong,
            !form.sending,
            Res.string.host_guides_report_note,
            actions.onNote,
            REPORT_NOTE_TAG,
        )
        form.problem?.let { SheetProblem(guideProblemText(it)) }
    }
}

@Composable
private fun reasonText(reason: String): String =
    stringResource(
        when (reason) {
            GuideReportReason.NO_SHOW -> Res.string.host_guides_report_reason_no_show
            GuideReportReason.LATE -> Res.string.host_guides_report_reason_late
            GuideReportReason.BEHAVIOUR -> Res.string.host_guides_report_reason_behaviour
            GuideReportReason.SAFETY -> Res.string.host_guides_report_reason_safety
            else -> Res.string.host_guides_report_reason_other
        },
    )

@Composable
private fun NoteField(
    value: String,
    length: Int,
    max: Int,
    tooLong: Boolean,
    enabled: Boolean,
    label: StringResource,
    onChange: (String) -> Unit,
    tag: String,
) {
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(label),
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                counter = stringResource(Res.string.note_counter, length, max),
                error = if (tooLong) stringResource(Res.string.note_too_long, max) else null,
                imeAction = ImeAction.Default,
                minLines = NOTE_LINES,
                testTag = tag,
            ),
    )
}

/** Room for a line or two before the box grows. */
private const val NOTE_LINES = 3

internal fun askTabTag(tab: AskTab) = "host_guides_tab_${tab.name.lowercase()}"

internal fun ownChoiceTag(id: String) = "host_guides_own_$id"

internal fun offerChoiceTag(id: String) = "host_guides_offer_$id"

internal fun starTag(n: Int) = "host_guides_star_$n"

internal fun reasonTag(reason: String) = "host_guides_reason_$reason"

internal const val ASK_SEARCH_FIELD_TAG = "host_guides_search_field"
internal const val ASK_SEARCH_TAG = "host_guides_search"
internal const val ASK_FEE_TAG = "host_guides_fee"
internal const val ASK_PAY_THROUGH_TAG = "host_guides_pay_through"
internal const val ASK_OWN_SEND_TAG = "host_guides_send_own"
internal const val ASK_SEERO_SEND_TAG = "host_guides_send_seero"
internal const val ASK_CHANGE_TAG = "host_guides_change"
internal const val REMOVE_CONFIRM_TAG = "host_guides_remove_confirm"
internal const val RATE_SEND_TAG = "host_guides_rate_send"
internal const val RATE_NOTE_TAG = "host_guides_rate_note"
internal const val REPORT_SEND_TAG = "host_guides_report_send"
internal const val REPORT_NOTE_TAG = "host_guides_report_note"
