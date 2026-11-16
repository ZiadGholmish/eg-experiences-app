package eg.bahr.feature.hostworkspace.presentation.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import co.touchlab.kermit.Logger
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

private class AndroidCameraPermission(
    private val context: Context,
    initial: CameraAccess,
) : CameraPermission {
    override var access: CameraAccess by mutableStateOf(initial)

    var launch: () -> Unit = {}

    override fun request() {
        if (access == CameraAccess.NotAsked || access == CameraAccess.Denied) launch()
    }

    override fun openSettings() {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .apply { if (context.findActivity() == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
            .onFailure { Logger.withTag(LOG_TAG).w(it) { "No settings page to open" } }
    }

    /** Back from Settings (or another app): a permission given or taken there shows at once. */
    fun recheck() {
        access =
            when {
                granted(context) -> CameraAccess.Granted
                // Taken back in Settings: Android lets the app ask again.
                access == CameraAccess.Granted -> CameraAccess.NotAsked
                else -> access
            }
    }

    /**
     * The system's answer. Refused while the app may still explain (`shouldShowRequestPermissionRationale`): it can ask
     * again. Refused without it: "Don't ask again", or the second refusal, so only Settings can allow it. Before the
     * first prompt the rationale is false too, which is why it is read only after an answer.
     */
    fun onAnswer(granted: Boolean) {
        val activity = context.findActivity()
        access =
            when {
                granted -> CameraAccess.Granted
                activity != null && activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> CameraAccess.Denied
                else -> CameraAccess.Blocked
            }
    }
}

@Composable
internal actual fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    val permission =
        remember(context) {
            val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            AndroidCameraPermission(
                context,
                when {
                    !hasCamera -> CameraAccess.NoCamera
                    granted(context) -> CameraAccess.Granted
                    else -> CameraAccess.NotAsked
                },
            )
        }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), permission::onAnswer)
    permission.launch = { launcher.launch(Manifest.permission.CAMERA) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (permission.access != CameraAccess.NoCamera) permission.recheck() }
    return permission
}

/**
 * CameraX's preview with ML Kit reading QR codes only, on the back camera, bound to the screen's lifecycle (it stops
 * in the background and when the screen leaves). Only the analysis use case is on: no photos are taken or kept.
 */
@Composable
internal actual fun TicketCamera(
    torchOn: Boolean,
    onCode: (String) -> Unit,
    onTorchAvailable: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val codes by rememberUpdatedState(onCode)
    val torch by rememberUpdatedState(onTorchAvailable)
    val controller =
        remember(context) {
            LifecycleCameraController(context).apply {
                cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            }
        }
    DisposableEffect(controller, lifecycleOwner) {
        val scanner =
            BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        val main = ContextCompat.getMainExecutor(context)
        controller.setImageAnalysisAnalyzer(
            main,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, main) { result ->
                result.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue }?.let(codes)
            },
        )
        controller.bindToLifecycle(lifecycleOwner)
        // The camera's facts are known once it is open: the torch state's first value says so.
        val torchObserver = Observer<Int> { torch(controller.cameraInfo?.hasFlashUnit() == true) }
        controller.torchState.observe(lifecycleOwner, torchObserver)
        onDispose {
            controller.torchState.removeObserver(torchObserver)
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            scanner.close()
        }
    }
    LaunchedEffect(controller, torchOn) {
        if (controller.cameraInfo?.hasFlashUnit() == true || !torchOn) controller.enableTorch(torchOn)
    }
    AndroidView(
        factory = { viewContext ->
            PreviewView(viewContext).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // A TextureView-backed preview clips and animates with Compose (SurfaceView would punch through it).
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                this.controller = controller
            }
        },
        modifier = modifier,
    )
}

private fun granted(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private const val LOG_TAG = "TicketCamera"
