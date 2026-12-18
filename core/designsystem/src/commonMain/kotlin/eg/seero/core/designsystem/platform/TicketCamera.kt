package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The ticket scanner's one platform seam (M5-M5; in core:designsystem since MG-M2, where guide mode scans too): the
 * camera permission and the camera reading QR codes. Android:
 * CameraX (`LifecycleCameraController` + `PreviewView`) with ML Kit's bundled barcode scanner through CameraX's
 * `MlKitAnalyzer`. iOS: AVFoundation (`AVCaptureSession` with `AVCaptureMetadataOutput`, which reads QR codes itself,
 * so Vision is not needed), in Kotlin/Native: no Swift bridge. Everything else (what a code means, the result, undo)
 * is common code.
 */
enum class CameraAccess {
    /** Not asked yet (Android also starts here after "Don't ask again": the system then answers at once). */
    NotAsked,

    Granted,

    /** Refused, and the app may ask again (Android, the first refusal). */
    Denied,

    /** Refused for good: only the system Settings can allow it (iOS after any refusal, Android after the second). */
    Blocked,

    /** No camera on this device (an iOS simulator, a camera-less tablet). */
    NoCamera,
}

/** The camera permission as the scanner sees it; [access] is snapshot state, read again when the app comes back. */
interface CameraPermission {
    val access: CameraAccess

    /** Shows the system prompt (when the platform still may). */
    fun request()

    /** Opens the app's page in the system Settings, where a refused camera is allowed. */
    fun openSettings()
}

@Composable
expect fun rememberCameraPermission(): CameraPermission

/**
 * The live camera, reading QR codes: each code's text goes to [onCode] (many times a second while it is in view; the
 * view model decides which to take). [torchOn] lights the torch where there is one; [onTorchAvailable] says whether
 * there is. Only drawn once [CameraPermission.access] is [CameraAccess.Granted].
 */
@Composable
expect fun TicketCamera(
    torchOn: Boolean,
    onCode: (String) -> Unit,
    onTorchAvailable: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
)
