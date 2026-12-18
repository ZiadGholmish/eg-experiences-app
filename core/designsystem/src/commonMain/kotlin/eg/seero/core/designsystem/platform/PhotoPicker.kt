package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable

/**
 * The system photo picker (M3-M4): Android's Photo Picker (`PickVisualMedia`, no storage permission), iOS's
 * `PHPickerViewController` (no library permission). Neither needs a library: Google publishes no multiplatform picker.
 * In the design system since MG-M1, its second caller (the guide's photo; the first is a review's photos).
 */
fun interface PhotoPicker {
    /** Opens the picker for at most [max] photos (at least 1; no more than the picker was made for). */
    fun pick(max: Int)
}

/**
 * The platform's picker, for at most [maxPhotos] photos at a time. Each picked photo is decoded at a bounded size,
 * turned upright (its EXIF orientation applied to the pixels) and re-encoded as a JPEG of at most
 * [PhotoCompression.MAX_EDGE] pixels on its long edge, off the main thread, before [onPicked] gets the JPEGs, so HEIC and WebP
 * come out as JPEG too. [onPicked]'s `failed` counts the photos that could not be read. What an upload may weigh is the
 * caller's contract, not the picker's.
 */
@Composable
expect fun rememberPhotoPicker(
    maxPhotos: Int,
    onPicked: (jpegs: List<ByteArray>, failed: Int) -> Unit,
): PhotoPicker

/** How a picked photo is compressed: a phone photo comes out near 0.3–0.6 MB. */
object PhotoCompression {
    /** Pixels on the long edge: sharp on a phone's full-screen view, a fraction of a camera original. */
    const val MAX_EDGE = 1600

    /** JPEG quality, 0–100. */
    const val JPEG_QUALITY = 82
}
