package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.pickup_sheet_body
import eg.seero.core.localization.generated.resources.pickup_sheet_closed
import eg.seero.core.localization.generated.resources.pickup_sheet_confirm
import eg.seero.core.localization.generated.resources.pickup_sheet_done
import eg.seero.core.localization.generated.resources.pickup_sheet_gone
import eg.seero.core.localization.generated.resources.pickup_sheet_keep
import eg.seero.core.localization.generated.resources.pickup_sheet_title
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.booking.presentation.components.PickupRow
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** What the "Change pickup" sheet's controls call (MK-M1). */
internal class PickupSheetActions(
    val onSelect: (pickupId: String) -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * "Change pickup" (MK-M1): the trip's pickups as radio rows with their times on the booking's date (the booking's own
 * picked at first), the coral "Board here", and "Keep my pickup". Busy (no swipe away) while the change is on its way.
 * Too late (PICKUP_CHANGE_CLOSED) leaves only "Close".
 */
@Composable
internal fun PickupSheetHost(
    sheet: PickupSheet,
    current: String?,
    date: LocalDate?,
    actions: PickupSheetActions,
    offline: Boolean = false,
) {
    SeeroBottomSheet(props = pickupSheetProps(sheet, current, actions, offline)) { PickupSheetBody(sheet, date, actions.onSelect) }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun PickupSheetContent(
    sheet: PickupSheet,
    current: String?,
    date: LocalDate?,
    offline: Boolean = false,
) {
    SeeroBottomSheetContent(pickupSheetProps(sheet, current, PickupSheetActions(), offline)) { PickupSheetBody(sheet, date) {} }
}

@Composable
private fun pickupSheetProps(
    sheet: PickupSheet,
    current: String?,
    actions: PickupSheetActions,
    offline: Boolean,
): SeeroBottomSheet.Props {
    if (sheet.problem == PickupProblem.Closed) {
        return SeeroBottomSheet.Props(
            title = stringResource(Res.string.pickup_sheet_title),
            onDismiss = actions.onDismiss,
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.pickup_sheet_done), onClick = actions.onDismiss),
        )
    }
    return SeeroBottomSheet.Props(
        title = stringResource(Res.string.pickup_sheet_title),
        onDismiss = actions.onDismiss,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(Res.string.pickup_sheet_confirm),
                    onClick = actions.onConfirm,
                    loading = sheet.sending,
                    enabled = !offline && sheet.canConfirm(current),
                    testTag = PICKUP_SHEET_CONFIRM_TAG,
                ),
            ),
        cancel =
            SeeroBottomSheet.Action(
                stringResource(Res.string.pickup_sheet_keep),
                onClick = actions.onDismiss,
                enabled = !sheet.sending,
            ),
        dismissible = !sheet.sending,
    )
}

@Composable
private fun PickupSheetBody(
    sheet: PickupSheet,
    date: LocalDate?,
    onSelect: (String) -> Unit,
) {
    // One emitter: the sheet lays its content out in its own column.
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        val closed = sheet.problem == PickupProblem.Closed
        if (!closed) {
            Text(
                text = stringResource(Res.string.pickup_sheet_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                sheet.choices.forEach { choice ->
                    PickupRow(choice, date, selected = choice.id == sheet.selectedId, onSelect = { onSelect(choice.id) })
                }
            }
        }
        val problem =
            when (val p = sheet.problem) {
                PickupProblem.Closed -> stringResource(Res.string.pickup_sheet_closed)
                PickupProblem.Gone -> stringResource(Res.string.pickup_sheet_gone)
                is PickupProblem.Failed -> p.error.localizedMessage()
                null -> null
            }
        problem?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(SeeroTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(SeeroSpacing.md)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag(PICKUP_SHEET_PROBLEM_TAG),
            )
        }
    }
}

/** For tests (MK-M1). */
internal const val PICKUP_SHEET_CONFIRM_TAG = "pickup_sheet_confirm"
internal const val PICKUP_SHEET_PROBLEM_TAG = "pickup_sheet_problem"
