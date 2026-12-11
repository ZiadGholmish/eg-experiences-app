package eg.bahr.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.bahr.core.catalog.presentation.components.InitialAvatar
import eg.bahr.core.catalog.presentation.components.Tint
import eg.bahr.core.designsystem.components.BahrBottomSheet
import eg.bahr.core.designsystem.components.BahrCard
import eg.bahr.core.designsystem.components.BahrErrorView
import eg.bahr.core.designsystem.components.BahrNoConnectionView
import eg.bahr.core.designsystem.components.BahrPillButton
import eg.bahr.core.designsystem.components.BahrPrimaryButton
import eg.bahr.core.designsystem.components.BahrSkeleton
import eg.bahr.core.designsystem.components.BahrSkeletonBlock
import eg.bahr.core.designsystem.components.BahrSkeletonLine
import eg.bahr.core.designsystem.components.StickyActionBar
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.lifecycle.RefreshesOnReturn
import eg.bahr.core.designsystem.platform.rememberPhotoPicker
import eg.bahr.core.designsystem.platform.rememberShareSheet
import eg.bahr.core.designsystem.theme.BahrBorder
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.action_retry
import eg.bahr.core.localization.generated.resources.action_share
import eg.bahr.core.localization.generated.resources.guide_assignments_entry_sub
import eg.bahr.core.localization.generated.resources.guide_assignments_title
import eg.bahr.core.localization.generated.resources.guide_code_body
import eg.bahr.core.localization.generated.resources.guide_code_copied
import eg.bahr.core.localization.generated.resources.guide_code_copy
import eg.bahr.core.localization.generated.resources.guide_code_new
import eg.bahr.core.localization.generated.resources.guide_code_share_text
import eg.bahr.core.localization.generated.resources.guide_code_title
import eg.bahr.core.localization.generated.resources.guide_created_notice
import eg.bahr.core.localization.generated.resources.guide_days_saved_notice
import eg.bahr.core.localization.generated.resources.guide_days_title
import eg.bahr.core.localization.generated.resources.guide_details_bio
import eg.bahr.core.localization.generated.resources.guide_details_title
import eg.bahr.core.localization.generated.resources.guide_edit
import eg.bahr.core.localization.generated.resources.guide_field_city
import eg.bahr.core.localization.generated.resources.guide_field_languages
import eg.bahr.core.localization.generated.resources.guide_field_phone
import eg.bahr.core.localization.generated.resources.guide_intro_body
import eg.bahr.core.localization.generated.resources.guide_intro_point_code
import eg.bahr.core.localization.generated.resources.guide_intro_point_days
import eg.bahr.core.localization.generated.resources.guide_intro_point_fee
import eg.bahr.core.localization.generated.resources.guide_intro_start
import eg.bahr.core.localization.generated.resources.guide_intro_title
import eg.bahr.core.localization.generated.resources.guide_photo_add
import eg.bahr.core.localization.generated.resources.guide_photo_change
import eg.bahr.core.localization.generated.resources.guide_photo_remove
import eg.bahr.core.localization.generated.resources.guide_photo_too_big
import eg.bahr.core.localization.generated.resources.guide_photo_unreadable
import eg.bahr.core.localization.generated.resources.guide_photo_uploading
import eg.bahr.core.localization.generated.resources.guide_rotate_body
import eg.bahr.core.localization.generated.resources.guide_rotate_confirm
import eg.bahr.core.localization.generated.resources.guide_rotate_keep
import eg.bahr.core.localization.generated.resources.guide_rotate_title
import eg.bahr.core.localization.generated.resources.guide_rotated_notice
import eg.bahr.core.localization.generated.resources.guide_title
import eg.bahr.core.localization.generated.resources.profile_saved
import eg.bahr.core.localization.isOffline
import eg.bahr.core.localization.isRetryable
import eg.bahr.core.localization.localizedMessage
import eg.bahr.feature.guide.model.GuideProfileDto
import eg.bahr.feature.guide.presentation.components.GUIDE_SUSPENDED_TAG
import eg.bahr.feature.guide.presentation.components.GuideSuspendedView
import eg.bahr.feature.guide.presentation.components.GuideTopBar
import eg.bahr.feature.guide.presentation.components.daysCountText
import eg.bahr.feature.guide.presentation.components.languageName
import eg.bahr.feature.guide.presentation.components.rememberClipboardWriter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Work as a trip guide (MG-M1), pushed from Profile. [onEdit] opens the profile's form: creating one when the account
 * has none, editing it otherwise. [onDays] opens the days calendar; [onAssignments] guide mode's Assignments (MG-M2).
 */
@Composable
internal fun GuideScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDays: () -> Unit,
    onAssignments: () -> Unit,
    viewModel: GuideViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from the form or the calendar, or the app brought forward: staff may have suspended the guide meanwhile.
    RefreshesOnReturn(viewModel::load)
    val picker = rememberPhotoPicker(maxPhotos = 1, onPicked = viewModel::photoPicked)
    val sharer = rememberShareSheet()
    val clipboard = rememberClipboardWriter()
    val scope = rememberCoroutineScope()
    val shareText = state.profile?.let { stringResource(Res.string.guide_code_share_text, it.inviteCode) }
    var rotateOpen by rememberSaveable { mutableStateOf(false) }

    GuideContent(
        state = state,
        actions =
            GuideActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onCreate = onEdit,
                onEdit = onEdit,
                onDays = onDays,
                onPickPhoto = { picker.pick(1) },
                onRemovePhoto = viewModel::removePhoto,
                onCopy = {
                    state.profile?.let { profile ->
                        scope.launch {
                            clipboard.write(profile.inviteCode)
                            viewModel.copied()
                        }
                    }
                },
                onShare = { anchor -> shareText?.let { sharer.shareText(it, anchor) } },
                onNewCode = { rotateOpen = true },
                onMessageShown = viewModel::messageShown,
                onAssignments = onAssignments,
            ),
    )
    if (rotateOpen) {
        BahrBottomSheet(
            props =
                rotateSheetProps(
                    onRotate = {
                        rotateOpen = false
                        viewModel.rotateInviteCode()
                    },
                    onDismiss = { rotateOpen = false },
                ),
        ) { RotateSheetBody() }
    }
}

/** "New code?": the old code stops working, so it is asked first. Shared with the screenshot test (sheet content only). */
@Composable
internal fun rotateSheetProps(
    onRotate: () -> Unit,
    onDismiss: () -> Unit,
) = BahrBottomSheet.Props(
    title = stringResource(Res.string.guide_rotate_title),
    onDismiss = onDismiss,
    actions =
        listOf(
            BahrBottomSheet.Action(
                text = stringResource(Res.string.guide_rotate_confirm),
                onClick = onRotate,
                testTag = ROTATE_CONFIRM_TAG,
            ),
        ),
    cancel = BahrBottomSheet.Action(text = stringResource(Res.string.guide_rotate_keep), onClick = onDismiss),
)

@Composable
internal fun RotateSheetBody() {
    Text(
        text = stringResource(Res.string.guide_rotate_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal class GuideActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCreate: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onDays: () -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onCopy: () -> Unit = {},
    /** The Share button's bounds in the root, for iPad's popover. */
    val onShare: (anchor: Rect?) -> Unit = {},
    val onNewCode: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    /** Guide mode's Assignments (MG-M2). */
    val onAssignments: () -> Unit = {},
)

/** Stateless, for the screenshot tests. A white (`surface`) page, as Profile's settings pages. */
@Composable
internal fun GuideContent(
    state: GuideUiState,
    actions: GuideActions,
) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.message?.let { messageText(it) }
    // The flag is cleared once the snackbar has gone (Profile's rule, M3-M0b review #1): clearing it first would cancel it.
    LaunchedEffect(message) {
        if (message != null) {
            try {
                snackbar.showSnackbar(message)
            } finally {
                actions.onMessageShown()
            }
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            GuideTopBar(stringResource(Res.string.guide_title), actions.onBack)
            val loadError = state.loadError
            when {
                state.suspended -> GuideSuspendedView(actions.onRetry, Modifier.weight(1f))
                state.loading -> ProfileSkeleton(Modifier.weight(1f))
                loadError?.isOffline == true -> BahrNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
                loadError != null ->
                    Box(Modifier.weight(1f)) {
                        BahrErrorView(
                            message = loadError.localizedMessage(),
                            retryLabel = stringResource(Res.string.action_retry),
                            onRetry = if (loadError.isRetryable) actions.onRetry else null,
                        )
                    }
                state.profile == null -> {
                    Intro(Modifier.weight(1f))
                    StickyActionBar {
                        BahrPrimaryButton(
                            text = stringResource(Res.string.guide_intro_start),
                            onClick = actions.onCreate,
                            modifier = Modifier.weight(1f).testTag(GUIDE_CREATE_TAG),
                        )
                    }
                }
                else -> Profile(state, state.profile, actions, Modifier.weight(1f))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(BahrSpacing.gutter)) { data ->
            Snackbar(
                shape = BahrTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun messageText(message: GuideMessage): String =
    when (message) {
        GuideMessage.Created -> stringResource(Res.string.guide_created_notice)
        GuideMessage.Saved -> stringResource(Res.string.profile_saved)
        GuideMessage.DaysSaved -> stringResource(Res.string.guide_days_saved_notice)
        GuideMessage.Rotated -> stringResource(Res.string.guide_rotated_notice)
        GuideMessage.Copied -> stringResource(Res.string.guide_code_copied)
        GuideMessage.PhotoUnreadable -> stringResource(Res.string.guide_photo_unreadable)
        GuideMessage.PhotoTooBig -> stringResource(Res.string.guide_photo_too_big)
        is GuideMessage.Failed -> message.error.localizedMessage()
    }

/** No profile yet: what being a guide means here (PLAN MG Q1–Q7, in a guide's words), above "Create guide profile". */
@Composable
private fun Intro(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = BahrSpacing.gutter, end = BahrSpacing.gutter, top = BahrSpacing.xs, bottom = BahrSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.lg),
    ) {
        Box(
            modifier = Modifier.size(BahrSize.stateDisc).clip(BahrTheme.shapes.full).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                BahrIcons.TravelExplore.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(BahrSize.iconState),
            )
        }
        Text(
            text = stringResource(Res.string.guide_intro_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.guide_intro_body),
            style = MaterialTheme.typography.bodyLarge,
            color = BahrTheme.colors.onSurfaceSecondary,
        )
        IntroPoint(BahrIcons.Badge, stringResource(Res.string.guide_intro_point_code))
        IntroPoint(BahrIcons.EventBusy, stringResource(Res.string.guide_intro_point_days))
        IntroPoint(BahrIcons.Payments, stringResource(Res.string.guide_intro_point_fee))
    }
}

@Composable
private fun IntroPoint(
    icon: BahrIcons,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(BahrSize.iconLarge),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Profile(
    state: GuideUiState,
    profile: GuideProfileDto,
    actions: GuideActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = BahrSpacing.gutter, end = BahrSpacing.gutter, top = BahrSpacing.xs, bottom = BahrSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(BahrSpacing.lg),
    ) {
        Header(state, profile, actions)
        // Guide mode (MG-M2): first under the name, the reason a guide opens this page on a trip day.
        AssignmentsRow(actions.onAssignments)
        InviteCard(profile.inviteCode, state.rotating, actions)
        // The days before the details: they change week to week, the details hardly ever.
        DaysRow(profile, actions.onDays)
        Details(profile, actions.onEdit)
    }
}

/** The photo (or the initial while there is none), the name and the city, and the photo's actions. */
@Composable
private fun Header(
    state: GuideUiState,
    profile: GuideProfileDto,
    actions: GuideActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
        InitialAvatar(name = profile.name, tint = Tint.Teal, size = BahrSize.avatarProfile, image = profile.photo?.url)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
            Text(
                text = profile.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = profile.city, style = MaterialTheme.typography.bodyMedium, color = BahrTheme.colors.onSurfaceSecondary)
            PhotoActions(state.photoBusy, profile.photo != null, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoActions(
    busy: Boolean,
    hasPhoto: Boolean,
    actions: GuideActions,
) {
    if (busy) {
        Text(
            text = stringResource(Res.string.guide_photo_uploading),
            style = MaterialTheme.typography.labelLarge,
            color = BahrTheme.colors.onSurfaceSecondary,
            modifier = Modifier.heightIn(min = BahrSize.touchTarget).padding(vertical = BahrSpacing.md),
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
        TextButton(onClick = actions.onPickPhoto, modifier = Modifier.testTag(PHOTO_PICK_TAG)) {
            Icon(
                BahrIcons.AddAPhoto.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(BahrSize.iconMedium),
            )
            Text(
                text = stringResource(if (hasPhoto) Res.string.guide_photo_change else Res.string.guide_photo_add),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = BahrSpacing.sm),
            )
        }
        if (hasPhoto) {
            TextButton(onClick = actions.onRemovePhoto, modifier = Modifier.testTag(PHOTO_REMOVE_TAG)) {
                Text(
                    text = stringResource(Res.string.guide_photo_remove),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** The six characters hosts find the guide by, left to right in Arabic too, with Copy, Share and New code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InviteCard(
    code: String,
    rotating: Boolean,
    actions: GuideActions,
) {
    BahrCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(BahrSpacing.lg), verticalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
            Text(
                text = stringResource(Res.string.guide_code_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.guide_code_body),
                style = MaterialTheme.typography.bodyMedium,
                color = BahrTheme.colors.onSurfaceSecondary,
            )
            Text(
                text = code,
                // A code reads left to right whatever the app's language.
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                color = if (rotating) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(BahrTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = BahrSpacing.md)
                        .testTag(INVITE_CODE_TAG),
                textAlign = TextAlign.Center,
            )
            var shareBounds by remember { mutableStateOf<Rect?>(null) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BahrSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm),
            ) {
                BahrPillButton(
                    modifier = Modifier.testTag(COPY_TAG),
                    props =
                        BahrPillButton.Props(
                            stringResource(Res.string.guide_code_copy),
                            BahrIcons.ContentCopy,
                            actions.onCopy,
                            enabled = !rotating,
                        ),
                )
                BahrPillButton(
                    modifier = Modifier.onPlaced { shareBounds = it.boundsInRoot() }.testTag(SHARE_TAG),
                    props =
                        BahrPillButton.Props(
                            stringResource(Res.string.action_share),
                            BahrIcons.IosShare,
                            { actions.onShare(shareBounds) },
                            enabled = !rotating,
                        ),
                )
                BahrPillButton(
                    modifier = Modifier.testTag(NEW_CODE_TAG),
                    props =
                        BahrPillButton.Props(
                            stringResource(Res.string.guide_code_new),
                            BahrIcons.History,
                            actions.onNewCode,
                            enabled = !rotating,
                        ),
                )
            }
        }
    }
}

/** The profile's details as hosts see them, with Edit. */
@Composable
private fun Details(
    profile: GuideProfileDto,
    onEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.guide_details_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = onEdit, modifier = Modifier.testTag(GUIDE_EDIT_TAG)) {
                Text(
                    stringResource(Res.string.guide_edit),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Group {
            DetailRow(BahrIcons.Smartphone, stringResource(Res.string.guide_field_phone), BahrFormat.ltr(profile.phone))
            Rule()
            DetailRow(BahrIcons.Place, stringResource(Res.string.guide_field_city), profile.city)
            Rule()
            DetailRow(BahrIcons.Translate, stringResource(Res.string.guide_field_languages), languageList(profile.languages))
            profile.bio?.let { bio ->
                Rule()
                DetailRow(BahrIcons.Person, stringResource(Res.string.guide_details_bio), bio)
            }
        }
    }
}

@Composable
private fun languageList(codes: List<String>): String = codes.map { languageName(it) }.joinToString(LIST_SEPARATOR)

/** A group of rows on `surfaceLow` with `extraLarge` corners, as Profile's groups. */
@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(BahrTheme.shapes.extraLarge)
            .background(BahrTheme.colors.surfaceLow),
    ) { content() }
}

@Composable
private fun Rule() = HorizontalDivider(thickness = BahrBorder.hairline, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun DetailRow(
    icon: BahrIcons,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(BahrSize.iconLarge),
        )
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = BahrTheme.colors.onSurfaceSecondary)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** "Days you can't work · 3 days", opening the calendar. */
@Composable
private fun DaysRow(
    profile: GuideProfileDto,
    onDays: () -> Unit,
) {
    val count = profile.unavailableDays.size
    val value = daysCountText(count)
    val title = stringResource(Res.string.guide_days_title)
    Group {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = BahrSize.touchTarget)
                    .clickable(onClick = onDays)
                    .semantics(mergeDescendants = true) { contentDescription = "$title, $value" }
                    .testTag(DAYS_ROW_TAG)
                    .padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BahrIcons.EventBusy.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(BahrSize.iconLarge),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Auto-mirrored: points to the reading end in both languages.
            Icon(
                BahrIcons.ChevronForward.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(BahrSize.iconLarge),
            )
        }
    }
}

/** Guide mode's way in (MG-M2): the hosts' requests, the accepted dates and their scanner. */
@Composable
private fun AssignmentsRow(onAssignments: () -> Unit) {
    val title = stringResource(Res.string.guide_assignments_title)
    val sub = stringResource(Res.string.guide_assignments_entry_sub)
    Group {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = BahrSize.touchTarget)
                    .clickable(onClick = onAssignments)
                    .semantics(mergeDescendants = true) { contentDescription = "$title, $sub" }
                    .testTag(ASSIGNMENTS_ROW_TAG)
                    .padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BahrIcons.QrCodeScanner.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(BahrSize.iconLarge),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(sub, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                BahrIcons.ChevronForward.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(BahrSize.iconLarge),
            )
        }
    }
}

/** The page while the profile loads: the title is known, the rest shimmers in the profile's shape. */
@Composable
private fun ProfileSkeleton(modifier: Modifier = Modifier) {
    BahrSkeleton(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = BahrSpacing.gutter, end = BahrSpacing.gutter, top = BahrSpacing.xs, bottom = BahrSpacing.lg),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            BahrSkeletonBlock(
                modifier = Modifier.size(BahrSize.avatarProfile),
                props = BahrSkeletonBlock.Props(shape = BahrTheme.shapes.full),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
                BahrSkeletonLine(props = BahrSkeletonLine.Props(widthFraction = SKELETON_NAME_FRACTION))
                BahrSkeletonLine(props = BahrSkeletonLine.Props(widthFraction = SKELETON_CITY_FRACTION))
            }
        }
        BahrSkeletonBlock(
            modifier = Modifier.fillMaxWidth().height(BahrSize.stateDisc + BahrSize.stateDisc),
            props = BahrSkeletonBlock.Props(shape = BahrTheme.shapes.card),
        )
        BahrSkeletonBlock(
            modifier = Modifier.fillMaxWidth().height(BahrSize.stateDisc + BahrSize.touchTarget),
            props = BahrSkeletonBlock.Props(shape = BahrTheme.shapes.extraLarge),
        )
    }
}

private const val LIST_SEPARATOR = " · "
private const val SKELETON_NAME_FRACTION = .6f
private const val SKELETON_CITY_FRACTION = .4f

internal const val GUIDE_CREATE_TAG = "guide_create"
internal const val ASSIGNMENTS_ROW_TAG = "guide_assignments_row"
internal const val GUIDE_EDIT_TAG = "guide_edit"
internal const val INVITE_CODE_TAG = "guide_invite_code"
internal const val COPY_TAG = "guide_copy"
internal const val SHARE_TAG = "guide_share"
internal const val NEW_CODE_TAG = "guide_new_code"
internal const val ROTATE_CONFIRM_TAG = "guide_rotate_confirm"
internal const val PHOTO_PICK_TAG = "guide_photo_pick"
internal const val PHOTO_REMOVE_TAG = "guide_photo_remove"
internal const val DAYS_ROW_TAG = "guide_days"
internal const val SUSPENDED_TAG = GUIDE_SUSPENDED_TAG
