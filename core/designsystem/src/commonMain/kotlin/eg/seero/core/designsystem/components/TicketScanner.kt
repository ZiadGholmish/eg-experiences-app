package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.platform.CameraAccess
import eg.seero.core.designsystem.platform.TicketCamera
import eg.seero.core.designsystem.platform.rememberCameraPermission
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_back
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_cancel
import eg.seero.core.localization.generated.resources.host_scan_camera_allow
import eg.seero.core.localization.generated.resources.host_scan_camera_blocked_body
import eg.seero.core.localization.generated.resources.host_scan_camera_body
import eg.seero.core.localization.generated.resources.host_scan_camera_denied_body
import eg.seero.core.localization.generated.resources.host_scan_camera_denied_title
import eg.seero.core.localization.generated.resources.host_scan_camera_title
import eg.seero.core.localization.generated.resources.host_scan_checking
import eg.seero.core.localization.generated.resources.host_scan_hint
import eg.seero.core.localization.generated.resources.host_scan_next
import eg.seero.core.localization.generated.resources.host_scan_no_camera_body
import eg.seero.core.localization.generated.resources.host_scan_no_camera_title
import eg.seero.core.localization.generated.resources.host_scan_open_settings
import eg.seero.core.localization.generated.resources.host_scan_ref_hint
import eg.seero.core.localization.generated.resources.host_scan_ref_label
import eg.seero.core.localization.generated.resources.host_scan_ref_submit
import eg.seero.core.localization.generated.resources.host_scan_ref_title
import eg.seero.core.localization.generated.resources.host_scan_torch_off
import eg.seero.core.localization.generated.resources.host_scan_torch_on
import eg.seero.core.localization.generated.resources.host_scan_type_ref
import eg.seero.core.localization.generated.resources.host_scan_undo
import org.jetbrains.compose.resources.stringResource

/**
 * The ticket scanner's page (M5-M5's host scanner; shared since MG-M2, when guide mode scans too): the top bar with the
 * torch, the camera with a square to aim into, and under it "Type a booking reference". A result rises from the bottom
 * over the camera as a [Panel] (a panel in the page rather than a modal sheet: the camera stays in view, and nothing can
 * swipe it away half read), read out as soon as it shows. "Scan next" (the one coral action) goes back to the camera,
 * and "Undo boarding" takes a mistaken boarding back.
 *
 * No business types: each mode turns its own scan state into [Props] and a [Panel] (its words, its tone), so what a
 * result means stays in the feature. The camera's copy (allow it, refused, none) is the same in every mode.
 */
interface TicketScanner {
    /** A result's colour and icon: green boarded, amber boarded before, red does not board, neutral anything else. */
    enum class Tone { Success, Warning, Error, Neutral }

    /**
     * The result over the camera. [notice]: a failed undo, in a red box under the result. [retry]: no answer came, so
     * "Try again" leads and "Scan next" follows. [canUndo]: there is someone to undo; [undoing] while the undo is out.
     */
    @Immutable
    data class Panel(
        val tone: Tone,
        val title: String,
        val lines: List<String> = emptyList(),
        val notice: String? = null,
        val retry: Boolean = false,
        val canUndo: Boolean = false,
        val undoing: Boolean = false,
    )

    /**
     * [checking]: a scan is out (a spinner over the square). [busy]: a scan or an undo is out, so a reference can't be
     * typed. [panel]: the result on screen, null while the camera is looking.
     */
    @Immutable
    data class Props(
        val title: String,
        val torchOn: Boolean = false,
        val checking: Boolean = false,
        val busy: Boolean = false,
        val panel: Panel? = null,
        val onBack: () -> Unit = {},
        val onTorch: () -> Unit = {},
        val onTypeRef: () -> Unit = {},
        val onNext: () -> Unit = {},
        val onRetry: () -> Unit = {},
        val onUndo: () -> Unit = {},
    )

    /** The reference form: [error] under the field (the feature's words for what is wrong with it). */
    @Immutable
    data class RefProps(
        val text: String,
        val error: String? = null,
        val onText: (String) -> Unit = {},
        val onSubmit: () -> Unit = {},
        val onDismiss: () -> Unit = {},
    )

    companion object {
        const val TORCH_TAG = "host_scan_torch"
        const val TYPE_REF_TAG = "host_scan_type_ref"
        const val ALLOW_TAG = "host_scan_allow"
        const val SETTINGS_TAG = "host_scan_settings"
        const val RESULT_TAG = "host_scan_result"
        const val NEXT_TAG = "host_scan_next"
        const val RETRY_TAG = "host_scan_retry"
        const val UNDO_TAG = "host_scan_undo"
        const val REF_FIELD_TAG = "host_scan_ref_field"
        const val REF_SUBMIT_TAG = "host_scan_ref_submit"
    }
}

/**
 * The scanner with the platform's camera: the camera is asked for once on arrival (the system prompt shows over the
 * explanation of why); refused, the page says so and offers the prompt again (Android, first refusal) or Settings, and
 * typing a reference works throughout. Each code the camera reads goes to [onCode] (many times a second: the caller
 * decides which to take). [onTorchOff]: the torch went off on its own (no torch, or the app left the screen: both
 * platforms open the camera dark again, M5-M5 review #6), so the caller's toggle must say so.
 */
@Composable
fun TicketScanner(
    props: TicketScanner.Props,
    onCode: (String) -> Unit,
    onTorchOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permission = rememberCameraPermission()
    val access = permission.access
    LaunchedEffect(access) { if (access == CameraAccess.NotAsked) permission.request() }
    var torchAvailable by remember { mutableStateOf(false) }
    val torchOff by rememberUpdatedState(onTorchOff)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { torchOff() }
    TicketScannerContent(
        props = props,
        access = access,
        torchAvailable = torchAvailable,
        onAllowCamera = permission::request,
        onOpenSettings = permission::openSettings,
        modifier = modifier,
        camera = { cameraModifier ->
            TicketCamera(
                torchOn = props.torchOn,
                onCode = onCode,
                onTorchAvailable = { available ->
                    torchAvailable = available
                    if (!available) torchOff()
                },
                modifier = cameraModifier,
            )
        },
    )
}

/**
 * Stateless, for the screenshot tests: [camera] is the live camera on a device and a plain ground in the tests
 * (Robolectric has no camera).
 */
@Composable
fun TicketScannerContent(
    props: TicketScanner.Props,
    access: CameraAccess,
    torchAvailable: Boolean,
    camera: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    onAllowCamera: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScannerTopBar(title = props.title, onBack = props.onBack) }
            if (access == CameraAccess.Granted && torchAvailable) {
                val on = props.torchOn
                IconButton(
                    onClick = props.onTorch,
                    modifier = Modifier.padding(end = SeeroSpacing.sm).size(SeeroSize.touchTarget).testTag(TicketScanner.TORCH_TAG),
                ) {
                    Icon(
                        (if (on) SeeroIcons.FlashlightOn else SeeroIcons.FlashlightOff).outlined(),
                        contentDescription = stringResource(if (on) Res.string.host_scan_torch_off else Res.string.host_scan_torch_on),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(SeeroSize.iconNav),
                    )
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (access == CameraAccess.Granted) {
                Viewfinder(camera, checking = props.checking)
            } else if (props.panel == null) {
                // A result (from a typed reference) takes the explanation's place, so it never covers its button (M5-M5 #4).
                CameraOff(access, onAllowCamera, onOpenSettings)
            }
            props.panel?.let { ResultPanel(it, props, Modifier.align(Alignment.BottomCenter)) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.md),
        ) {
            ScannerOutlinedButton(
                text = stringResource(Res.string.host_scan_type_ref),
                onClick = props.onTypeRef,
                leadingIcon = SeeroIcons.Keyboard,
                enabled = !props.busy,
                modifier = Modifier.testTag(TicketScanner.TYPE_REF_TAG),
            )
        }
    }
}

/**
 * Typing a booking reference: one field, left to right, in capitals; "Board" sends it as a scan. [inSheet] false draws
 * the sheet's content in place, for the screenshot tests.
 */
@Composable
fun TicketRefSheet(
    props: TicketScanner.RefProps,
    inSheet: Boolean = true,
) {
    val sheet =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_scan_ref_title),
            onDismiss = props.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_scan_ref_submit),
                        onClick = props.onSubmit,
                        testTag = TicketScanner.REF_SUBMIT_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = props.onDismiss),
        )
    val field: @Composable () -> Unit = {
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.host_scan_ref_label),
                    value = props.text,
                    onValueChange = props.onText,
                    support = stringResource(Res.string.host_scan_ref_hint),
                    error = props.error,
                    leftToRight = true,
                    keyboard = SeeroFormField.Keyboard.Code,
                    imeAction = ImeAction.Done,
                    onImeAction = props.onSubmit,
                    testTag = TicketScanner.REF_FIELD_TAG,
                ),
        )
    }
    if (inSheet) SeeroBottomSheet(props = sheet) { field() } else SeeroBottomSheetContent(sheet) { field() }
}

/** The handoff's 64dp top bar: a back arrow (it mirrors in RTL) and the title, as host mode's and the guide pages'. */
@Composable
private fun ScannerTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.topBar).padding(horizontal = SeeroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.ArrowBack.outlined(),
                contentDescription = stringResource(Res.string.action_back),
                // Set, not inherited: iOS roots have no Scaffold to provide a content colour.
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(SeeroSize.iconNav),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        }
    }
}

/** A way that is not the screen's step forward: outlined, never coral (the bottom sheets' cancel style). */
@Composable
private fun ScannerOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: SeeroIcons? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = SeeroTheme.shapes.full,
        modifier = modifier.fillMaxWidth().heightIn(min = SeeroSize.touchTarget),
    ) {
        leadingIcon?.let {
            Icon(
                it.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = SeeroSpacing.sm).size(SeeroSize.iconMedium),
            )
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    }
}

/** The camera full width on the media ground, a square to aim into with the dim around it, and the hint under it. */
@Composable
private fun BoxScope.Viewfinder(
    camera: @Composable (Modifier) -> Unit,
    checking: Boolean,
) {
    val scrim = SeeroTheme.colors.scrim
    val marks = SeeroTheme.colors.onMediaGround
    val corner = SeeroTheme.shapes.large.topStart
    Box(Modifier.matchParentSize().background(SeeroTheme.colors.mediaGround)) { camera(Modifier.matchParentSize()) }
    Box(
        Modifier
            .matchParentSize()
            .clearAndSetSemantics {}
            .drawWithCache {
                val side =
                    minOf(
                        SeeroSize.scanFrame.toPx(),
                        size.width - SeeroSpacing.xxl.toPx() * 2,
                        size.height - SeeroSpacing.xxl.toPx() * 2,
                    )
                val frame = Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
                val radius = corner.toPx(frame.size, this)
                // The dim everywhere but the square: the window is cut out with even-odd filling.
                val dim =
                    Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(Offset.Zero, size))
                        addRoundRect(RoundRect(frame, CornerRadius(radius)))
                    }
                val stroke = SeeroSize.scanFrameStroke.toPx()
                val arm = SeeroSize.scanFrameCorner.toPx()
                onDrawBehind {
                    drawPath(dim, scrim)
                    // Four corner marks, each two arms from the corner.
                    listOf(
                        frame.topLeft to Offset(1f, 1f),
                        frame.topRight to Offset(-1f, 1f),
                        frame.bottomLeft to Offset(1f, -1f),
                        frame.bottomRight to Offset(-1f, -1f),
                    ).forEach { (point, toward) ->
                        drawLine(marks, point, point + Offset(arm * toward.x, 0f), stroke, StrokeCap.Round)
                        drawLine(marks, point, point + Offset(0f, arm * toward.y), stroke, StrokeCap.Round)
                    }
                }
            },
    )
    if (checking) {
        CircularProgressIndicator(
            color = SeeroTheme.colors.onMediaGround,
            modifier = Modifier.align(Alignment.Center).size(SeeroSize.touchTarget),
        )
    }
    Text(
        text = stringResource(if (checking) Res.string.host_scan_checking else Res.string.host_scan_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = SeeroTheme.colors.onMediaGround,
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = SeeroSpacing.xl, vertical = SeeroSpacing.xl)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** No camera to show: not asked yet (the prompt is up), refused, refused for good, or none on the device. */
@Composable
private fun CameraOff(
    access: CameraAccess,
    onAllowCamera: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val (title, body) =
        when (access) {
            CameraAccess.NoCamera -> Res.string.host_scan_no_camera_title to Res.string.host_scan_no_camera_body
            CameraAccess.Denied -> Res.string.host_scan_camera_denied_title to Res.string.host_scan_camera_denied_body
            CameraAccess.Blocked -> Res.string.host_scan_camera_denied_title to Res.string.host_scan_camera_blocked_body
            else -> Res.string.host_scan_camera_title to Res.string.host_scan_camera_body
        }
    Column(
        modifier = Modifier.fillMaxSize().padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(
                        SeeroSize.stateDisc,
                    ).clip(SeeroTheme.shapes.full)
                    .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                (if (access == CameraAccess.NotAsked) SeeroIcons.QrCodeScanner else SeeroIcons.NoPhotography).outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(SeeroSize.iconState),
            )
        }
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
            textAlign = TextAlign.Center,
        )
        when (access) {
            CameraAccess.NotAsked, CameraAccess.Denied ->
                ScannerOutlinedButton(
                    stringResource(Res.string.host_scan_camera_allow),
                    onAllowCamera,
                    Modifier.testTag(TicketScanner.ALLOW_TAG),
                )
            CameraAccess.Blocked ->
                ScannerOutlinedButton(
                    stringResource(Res.string.host_scan_open_settings),
                    onOpenSettings,
                    Modifier.testTag(TicketScanner.SETTINGS_TAG),
                )
            else -> Unit
        }
    }
}

/** A result's tint and icon. */
private class PanelLook(
    val container: Color,
    val content: Color,
    val icon: ImageVector,
)

@Composable
private fun panelLook(tone: TicketScanner.Tone): PanelLook {
    val scheme = MaterialTheme.colorScheme
    val colors = SeeroTheme.colors
    return when (tone) {
        TicketScanner.Tone.Success -> PanelLook(colors.successContainer, colors.onSuccessContainer, SeeroIcons.CheckCircle.filled())
        TicketScanner.Tone.Warning -> PanelLook(scheme.secondaryContainer, scheme.onSecondaryContainer, SeeroIcons.History.outlined())
        TicketScanner.Tone.Error -> PanelLook(scheme.errorContainer, scheme.onErrorContainer, SeeroIcons.Error.filled())
        TicketScanner.Tone.Neutral -> PanelLook(colors.surfaceLow, scheme.onSurface, SeeroIcons.Info.outlined())
    }
}

@Composable
private fun ResultPanel(
    panel: TicketScanner.Panel,
    props: TicketScanner.Props,
    modifier: Modifier = Modifier,
) {
    val look = panelLook(panel.tone)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.sheet)
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.gutter, bottom = SeeroSpacing.md)
                .testTag(TicketScanner.RESULT_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.large)
                    .background(look.container)
                    .padding(SeeroSpacing.lg)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            Icon(look.icon, contentDescription = null, tint = look.content, modifier = Modifier.size(SeeroSize.iconSheet))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    panel.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = look.content,
                    modifier = Modifier.semantics { heading() },
                )
                panel.lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = look.content) }
            }
        }
        panel.notice?.let { notice ->
            Text(
                text = notice,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(SeeroTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(SeeroSpacing.md)
                        .semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        if (panel.retry) {
            SeeroPrimaryButton(
                text = stringResource(Res.string.action_retry),
                onClick = props.onRetry,
                modifier = Modifier.fillMaxWidth().testTag(TicketScanner.RETRY_TAG),
            )
            ScannerOutlinedButton(stringResource(Res.string.host_scan_next), props.onNext, Modifier.testTag(TicketScanner.NEXT_TAG))
        } else {
            SeeroPrimaryButton(
                text = stringResource(Res.string.host_scan_next),
                onClick = props.onNext,
                leadingIcon = SeeroIcons.QrCodeScanner.outlined(),
                enabled = !panel.undoing,
                modifier = Modifier.fillMaxWidth().testTag(TicketScanner.NEXT_TAG),
            )
        }
        if (panel.canUndo) {
            TextButton(
                onClick = props.onUndo,
                enabled = !panel.undoing,
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag(TicketScanner.UNDO_TAG),
            ) {
                if (panel.undoing) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = SeeroSize.connector,
                        modifier = Modifier.padding(end = SeeroSpacing.sm).size(SeeroSize.iconMedium),
                    )
                } else {
                    Icon(
                        SeeroIcons.Undo.outlined(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = SeeroSpacing.sm).size(SeeroSize.iconMedium),
                    )
                }
                Text(
                    stringResource(Res.string.host_scan_undo),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
