package eg.bahr.feature.hostworkspace.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.hasTorch
import platform.AVFoundation.isTorchModeSupported
import platform.AVFoundation.requestAccessForMediaType
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

private class IosCameraPermission : CameraPermission {
    override var access: CameraAccess by mutableStateOf(current())

    override fun request() {
        if (access != CameraAccess.NotAsked) return
        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { _ ->
            // The answer arrives on an arbitrary queue; snapshot state is written on the main one.
            dispatch_async(dispatch_get_main_queue()) { access = current() }
        }
    }

    override fun openSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    fun recheck() {
        access = current()
    }

    private companion object {
        /** iOS asks once: after a refusal only Settings can allow the camera, so a refusal is [CameraAccess.Blocked]. */
        fun current(): CameraAccess =
            when {
                AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) == null -> CameraAccess.NoCamera
                else ->
                    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
                        AVAuthorizationStatusAuthorized -> CameraAccess.Granted
                        AVAuthorizationStatusNotDetermined -> CameraAccess.NotAsked
                        // Denied, or restricted (parental controls, a managed device).
                        else -> CameraAccess.Blocked
                    }
            }
    }
}

@Composable
internal actual fun rememberCameraPermission(): CameraPermission {
    val permission = remember { IosCameraPermission() }
    // Back from Settings: a camera allowed there shows at once.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permission.recheck() }
    return permission
}

/** The capture session: the back camera into a metadata output that reports QR codes on the main queue. */
@OptIn(ExperimentalForeignApi::class)
private class QrCaptureSession(
    onCode: (String) -> Unit,
) {
    val session = AVCaptureSession()
    private val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)

    /** Held here: the output keeps its delegate weakly. */
    private val delegate =
        object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
            override fun captureOutput(
                output: AVCaptureOutput,
                didOutputMetadataObjects: List<*>,
                fromConnection: AVCaptureConnection,
            ) {
                didOutputMetadataObjects
                    .firstNotNullOfOrNull { (it as? AVMetadataMachineReadableCodeObject)?.stringValue }
                    ?.let(onCode)
            }
        }

    val hasTorch: Boolean get() = device?.hasTorch == true && device.isTorchModeSupported(AVCaptureTorchModeOn)

    init {
        device?.let { camera ->
            val input = AVCaptureDeviceInput.deviceInputWithDevice(camera, null)
            if (input != null && session.canAddInput(input)) session.addInput(input)
            val output = AVCaptureMetadataOutput()
            if (session.canAddOutput(output)) {
                session.addOutput(output)
                output.setMetadataObjectsDelegate(delegate, dispatch_get_main_queue())
                // Set after adding: the output only knows which types it can read once it is in the session.
                output.metadataObjectTypes = listOf(AVMetadataObjectTypeQRCode)
            }
        }
    }

    /**
     * This session's own serial queue (Apple's AVCam pattern, review #2): starting blocks for a while, so it is off the
     * main thread, and a start and the stop that follows a quick open-and-back run in that order, never overlapping, so
     * the session is never left running with no screen.
     */
    private val sessionQueue = dispatch_queue_create("eg.bahr.hostworkspace.camera", null)

    fun start() = dispatch_async(sessionQueue) { session.startRunning() }

    fun stop() = dispatch_async(sessionQueue) { session.stopRunning() }

    fun torch(on: Boolean) {
        val camera = device ?: return
        if (!hasTorch) return
        if (camera.lockForConfiguration(null)) {
            camera.torchMode = if (on) AVCaptureTorchModeOn else AVCaptureTorchModeOff
            camera.unlockForConfiguration()
        }
    }
}

/** A plain view whose preview layer follows its bounds (Compose resizes the view; layers do not resize themselves). */
@OptIn(ExperimentalForeignApi::class)
private class CameraPreviewView(
    session: AVCaptureSession,
) : UIView(frame = CGRectZero.readValue()) {
    private val preview =
        AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }

    init {
        backgroundColor = UIColor.blackColor
        layer.addSublayer(preview)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        // No implicit animation: the layer must land with the view, not slide after it.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        bounds.useContents { preview.frame = this.readValue() }
        CATransaction.commit()
    }
}

/**
 * Non-interactive and hidden from VoiceOver: the Compose frame and buttons over it say what to do, and every touch is
 * Compose's.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun TicketCamera(
    torchOn: Boolean,
    onCode: (String) -> Unit,
    onTorchAvailable: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val codes by rememberUpdatedState(onCode)
    val torchAvailable by rememberUpdatedState(onTorchAvailable)
    val capture = remember { QrCaptureSession { codes(it) } }
    DisposableEffect(capture) {
        capture.start()
        onDispose {
            capture.torch(false)
            capture.stop()
        }
    }
    // In the background iOS interrupts the session itself and resumes it on return, so no lifecycle handling here.
    LaunchedEffect(capture) { torchAvailable(capture.hasTorch) }
    LaunchedEffect(capture, torchOn) { capture.torch(torchOn) }
    UIKitView(
        factory = { CameraPreviewView(capture.session) },
        modifier = modifier,
        properties = UIKitInteropProperties(interactionMode = null, isNativeAccessibilityEnabled = false),
    )
}
