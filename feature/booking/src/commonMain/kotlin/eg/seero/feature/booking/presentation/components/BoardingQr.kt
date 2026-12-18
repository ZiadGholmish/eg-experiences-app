package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroTheme
import io.github.alexzhirkevich.qrose.QroseEncoders
import io.github.alexzhirkevich.qrose.matrix.Matrix2D
import io.github.alexzhirkevich.qrose.matrix.QR
import io.github.alexzhirkevich.qrose.matrix.qr.QrErrorCorrection
import kotlin.math.floor
import kotlin.math.min

/**
 * The booking's boarding QR (M5-M4): [payload] (openapi `TicketCode.qrPayload`) drawn as it is, black on white in
 * every theme with the standard 4-module quiet zone, [SeeroSize.ticketQr] square. [description] is what a screen reader
 * says for it.
 *
 * Encoded by qrose's pure-Kotlin encoder and drawn here, so the colours and the module grid are the app's: each module
 * is a whole number of pixels, so no anti-aliased seams blur the edges a camera looks for. Never mirrored in RTL: a
 * mirrored code is a different code.
 */
@Composable
internal fun BoardingQr(
    payload: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(payload) { encodeBoardingQr(payload) }
    val ink = SeeroTheme.colors.qrInk
    val ground = SeeroTheme.colors.qrGround
    Spacer(
        modifier
            .size(SeeroSize.ticketQr)
            .semantics {
                contentDescription = description
                role = Role.Image
            }.drawWithCache {
                val modules = matrix.width + 2 * QUIET_ZONE_MODULES
                // Whole pixels per module, the code centred in what is left over (which is quiet zone too).
                val cell = floor(min(size.width, size.height) / modules)
                val side = cell * modules
                val origin =
                    Offset(
                        floor((size.width - side) / 2) + cell * QUIET_ZONE_MODULES,
                        floor((size.height - side) / 2) + cell * QUIET_ZONE_MODULES,
                    )
                val dark = darkModules(matrix, origin, cell)
                onDrawBehind {
                    drawRect(ground)
                    drawPath(dark, ink)
                }
            },
    )
}

/**
 * [payload] as a QR matrix: error correction M (about 15% of the code may be lost to a cracked screen or glare). The
 * contract's base64url payload has lower-case letters, so the encoder takes byte mode, as the contract asks.
 */
internal fun encodeBoardingQr(payload: String): Matrix2D = QroseEncoders.QR(QrErrorCorrection.M).encode(payload)

/** The dark modules as one path, a rectangle per run of dark modules in a row (far fewer shapes than one per module). */
private fun darkModules(
    matrix: Matrix2D,
    origin: Offset,
    cell: Float,
): Path =
    Path().apply {
        for (y in 0 until matrix.height) addDarkRuns(matrix, y, origin, cell)
    }

/** Row [y]'s runs of dark modules, one rectangle each. */
private fun Path.addDarkRuns(
    matrix: Matrix2D,
    y: Int,
    origin: Offset,
    cell: Float,
) {
    var x = 0
    while (x < matrix.width) {
        if (!matrix[x, y]) {
            x++
            continue
        }
        val start = x
        while (x < matrix.width && matrix[x, y]) x++
        addRect(
            Rect(
                left = origin.x + start * cell,
                top = origin.y + y * cell,
                right = origin.x + x * cell,
                bottom = origin.y + (y + 1) * cell,
            ),
        )
    }
}

/** The light margin a reader needs round a QR code (ISO/IEC 18004: four modules). */
private const val QUIET_ZONE_MODULES = 4
