package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.host_cancel
import eg.seero.core.localization.generated.resources.host_group_change_note
import eg.seero.core.localization.generated.resources.host_group_edit_intro
import eg.seero.core.localization.generated.resources.host_group_edit_title
import eg.seero.core.localization.generated.resources.host_group_field
import eg.seero.core.localization.generated.resources.host_group_field_hint
import eg.seero.core.localization.generated.resources.host_group_invalid
import eg.seero.core.localization.generated.resources.host_group_no_answer
import eg.seero.core.localization.generated.resources.host_group_no_link
import eg.seero.core.localization.generated.resources.host_group_not_open
import eg.seero.core.localization.generated.resources.host_group_nothing_to_paste
import eg.seero.core.localization.generated.resources.host_group_paste
import eg.seero.core.localization.generated.resources.host_group_placeholder
import eg.seero.core.localization.generated.resources.host_group_remove_body
import eg.seero.core.localization.generated.resources.host_group_remove_confirm
import eg.seero.core.localization.generated.resources.host_group_remove_title
import eg.seero.core.localization.generated.resources.host_group_replace_title
import eg.seero.core.localization.generated.resources.host_group_save
import eg.seero.core.localization.generated.resources.host_group_save_note
import eg.seero.core.localization.generated.resources.host_group_too_soon
import eg.seero.core.localization.generated.resources.host_group_too_soon_unknown
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.hostworkspace.presentation.components.cairoTime
import eg.seero.feature.hostworkspace.presentation.components.rememberClipboardReader
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal class GroupLinkEditorActions(
    val onInput: (String) -> Unit = {},
    val onPasted: (String?) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * Pasting the group's invite link (MW2-M1): the field (left to right, the URL keyboard), "Paste" from the clipboard,
 * and Save, which sends nothing. Replacing a link says it must then be sent again. "Save" is the sheet's coral step:
 * the manifest's sticky broadcast is behind the sheet, so it is the one step on screen.
 */
@Composable
internal fun GroupLinkEditorSheet(
    editor: GroupLinkEditor,
    actions: GroupLinkEditorActions,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(if (editor.replacing) Res.string.host_group_replace_title else Res.string.host_group_edit_title),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_group_save),
                        onClick = actions.onSave,
                        loading = editor.saving,
                        enabled = editor.input.isNotBlank(),
                        testTag = GROUP_SAVE_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !editor.saving),
            dismissible = !editor.saving,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(if (editor.replacing) Res.string.host_group_change_note else Res.string.host_group_edit_intro))
        // The field's own error line says a malformed link; every other problem is the box under it.
        val invalid = editor.problem == GroupLinkProblem.Invalid
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.host_group_field),
                    value = editor.input,
                    onValueChange = actions.onInput,
                    enabled = !editor.saving,
                    leadingIcon = SeeroIcons.Groups,
                    placeholder = stringResource(Res.string.host_group_placeholder),
                    support = stringResource(Res.string.host_group_field_hint),
                    supportIsHelp = true,
                    error = if (invalid) invalidLinkText() else null,
                    // A link reads left to right inside Arabic too.
                    leftToRight = true,
                    keyboard = SeeroFormField.Keyboard.Url,
                    imeAction = ImeAction.Done,
                    onImeAction = actions.onSave,
                    testTag = GROUP_FIELD_TAG,
                ),
        )
        val clipboard = rememberClipboardReader()
        val scope = rememberCoroutineScope()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            // Reads the clipboard on this tap only (iOS asks the user first); the view model takes what it found.
            TextButton(
                onClick = { scope.launch { actions.onPasted(clipboard.read()) } },
                enabled = !editor.saving,
                modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(GROUP_PASTE_TAG),
            ) {
                Text(
                    stringResource(Res.string.host_group_paste),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        SheetLine(stringResource(Res.string.host_group_save_note))
        editor.problem?.takeIf { !invalid }?.let { SheetProblem(groupLinkProblemText(it)) }
    }
}

internal class GroupLinkRemovalActions(
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** "Remove the group link?": what removing does, then the red step (it cannot be undone; a new link can be added). */
@Composable
internal fun GroupLinkRemovalSheet(
    removal: GroupLinkRemoval,
    actions: GroupLinkRemovalActions,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_group_remove_title),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_group_remove_confirm),
                        style = SeeroBottomSheet.Action.Style.Destructive,
                        onClick = actions.onConfirm,
                        loading = removal.removing,
                        testTag = GROUP_REMOVE_CONFIRM_TAG,
                    ),
                ),
            cancel =
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_cancel),
                    onClick = actions.onDismiss,
                    enabled = !removal.removing,
                ),
            dismissible = !removal.removing,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(Res.string.host_group_remove_body))
        removal.problem?.let { SheetProblem(groupLinkProblemText(it)) }
    }
}

/** A group-link problem in words; an unmapped error is the error's own localised text (never the server's message). */
@Composable
internal fun groupLinkProblemText(problem: GroupLinkProblem): String =
    when (problem) {
        GroupLinkProblem.Invalid -> invalidLinkText()
        GroupLinkProblem.NothingToPaste -> stringResource(Res.string.host_group_nothing_to_paste)
        GroupLinkProblem.NotOpen -> stringResource(Res.string.host_group_not_open)
        is GroupLinkProblem.TooSoon ->
            problem.at?.let { stringResource(Res.string.host_group_too_soon, SeeroFormat.ltr(cairoTime(it))) }
                ?: stringResource(Res.string.host_group_too_soon_unknown)
        GroupLinkProblem.NoLink -> stringResource(Res.string.host_group_no_link)
        GroupLinkProblem.NoAnswer -> stringResource(Res.string.host_group_no_answer)
        is GroupLinkProblem.Other -> problem.error.localizedMessage()
    }

/** The refusal, with the link's shape kept left to right inside Arabic. */
@Composable
private fun invalidLinkText(): String =
    stringResource(Res.string.host_group_invalid, SeeroFormat.ltr(stringResource(Res.string.host_group_placeholder)))

internal const val GROUP_FIELD_TAG = "host_group_field"
internal const val GROUP_PASTE_TAG = "host_group_paste"
internal const val GROUP_SAVE_TAG = "host_group_save"
internal const val GROUP_REMOVE_CONFIRM_TAG = "host_group_remove_confirm"
