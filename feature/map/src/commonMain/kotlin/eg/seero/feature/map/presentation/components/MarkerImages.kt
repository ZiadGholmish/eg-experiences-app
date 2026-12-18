package eg.seero.feature.map.presentation.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.catalog.presentation.components.colors
import eg.seero.core.catalog.presentation.components.toneTint
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import kotlin.math.ceil

/** A pin's colours: the pill, stem and dot are [fill], the label [content]; [outline] rings it, if any. */
@Immutable
internal data class PinColors(
    val fill: Color,
    val content: Color,
    val outline: Color? = null,
)

/**
 * Draws the map's markers as pictures, in common code, so Android and iOS show the very same pin in
 * the app's own font and colours (map.html `.pin`: a price pill, a short stem, a dot on the spot).
 * A Google map marker is a picture on both platforms; drawing it here keeps the Swift bridge free of
 * any design decision.
 */
@Composable
internal fun rememberMarkerPainter(): MarkerPainter {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val style = MaterialTheme.typography.labelLarge
    val ring = MaterialTheme.colorScheme.surface
    return remember(measurer, density, direction, style, ring) { MarkerPainter(measurer, density, direction, style, ring) }
}

internal class MarkerPainter(
    private val measurer: TextMeasurer,
    private val density: Density,
    private val direction: LayoutDirection,
    private val style: TextStyle,
    /** The dot's ring and a selected pin's outline: the page colour, so they read on any map tile. */
    private val ring: Color,
) {
    private val padH = with(density) { SeeroSpacing.md.toPx() }
    private val padV = with(density) { SeeroSpacing.sm.toPx() }
    private val stemWidth = with(density) { SeeroSize.connector.toPx() }
    private val stemHeight = with(density) { SeeroSize.pinStem.toPx() }
    private val dotRadius = with(density) { SeeroSize.pinDot.toPx() } / 2
    private val ringWidth = with(density) { SeeroBorder.selected.toPx() }
    private val hairline = with(density) { SeeroBorder.hairline.toPx() }
    private val stack = with(density) { SeeroSpacing.xs.toPx() }

    /**
     * Pictures already drawn, by what they show. A tap changes two pins (the old and new selection), so
     * the rest keep their very picture, and the platform maps (iOS caches its `UIImage`s by picture)
     * convert only those two. Bounded by the map's content: each pin selected (drawn grown) or not.
     * The selected pin's spring (M4-M9) scales
     * that one grown picture on the way and draws nothing new. Only touched from composition.
     */
    private val drawn = mutableMapOf<DrawnKey, MarkerImage>()

    private data class DrawnKey(
        val label: String,
        val colors: PinColors,
        val selected: Boolean,
        val scale: Float = 1f,
        /** A cluster's count ([cluster]); null for a trip's pin. */
        val count: String? = null,
    )

    /**
     * A pin: [label] in a pill over a stem and a dot, anchored on the dot's centre. [selected] rings the
     * pill in the page colour, so the open card's pin stands out on the map. [scale] draws the whole
     * pin that much bigger, sharp (the selected pin, [SeeroMotion.PinSelectedScale], M4-M9).
     */
    fun pin(
        label: String,
        colors: PinColors,
        selected: Boolean = false,
        scale: Float = 1f,
    ): MarkerImage = drawn.getOrPut(DrawnKey(label, colors, selected, scale = scale)) { drawPin(label, colors, selected, scale) }

    private fun drawPin(
        label: String,
        colors: PinColors,
        selected: Boolean,
        scale: Float,
    ): MarkerImage {
        val text = measurer.measure(label, style.copy(color = colors.content), layoutDirection = direction, density = density)
        // The ring is drawn inside the picture, so the pill sits inset by it on every side.
        val inset = ringWidth
        val pillW = text.size.width + 2 * padH
        val pillH = text.size.height + 2 * padV
        val dotOuter = dotRadius + ringWidth
        val width = pillW + 2 * inset
        val height = inset + pillH + stemHeight + 2 * dotOuter
        val bitmap = ImageBitmap(ceil(width * scale).toInt(), ceil(height * scale).toInt())
        // The picture's own middle (its width rounded up), unscaled: where the stem and dot stand.
        val centerX = bitmap.width / scale / 2f
        val dotCenterY = inset + pillH + stemHeight + dotOuter
        draw(bitmap, scale) {
            val pillTopLeft = Offset(inset, inset)
            val corner = CornerRadius(pillH / 2)
            drawRect(colors.fill, Offset(centerX - stemWidth / 2, inset + pillH), Size(stemWidth, stemHeight))
            drawCircle(ring, dotOuter, Offset(centerX, dotCenterY))
            drawCircle(colors.fill, dotRadius, Offset(centerX, dotCenterY))
            if (selected) {
                drawRoundRect(ring, Offset.Zero, Size(pillW + 2 * inset, pillH + 2 * inset), CornerRadius(pillH / 2 + inset))
            }
            drawRoundRect(colors.fill, pillTopLeft, Size(pillW, pillH), corner)
            colors.outline?.let { drawRoundRect(it, pillTopLeft, Size(pillW, pillH), corner, style = Stroke(hairline)) }
            drawText(text, topLeft = Offset(inset + padH, inset + padV))
        }
        return MarkerImage(bitmap, anchorX = .5f, anchorY = dotCenterY * scale / bitmap.height)
    }

    /**
     * A cluster (M5-M3): one pin's anatomy (a pill over a stem and a dot, anchored on the dot) so it
     * stands among the pins it replaces, with [count] in a round badge at the reading start and [label]
     * (its lowest price, "From 380 EGP") after it. A second pill peeks out above it, so it reads as a
     * stack of pins rather than one more trip; the front pill is ringed in the page colour to part the
     * two. The badge is the pill's colours turned around.
     */
    fun cluster(
        count: String,
        label: String,
        colors: PinColors,
    ): MarkerImage = drawn.getOrPut(DrawnKey(label, colors, selected = false, count = count)) { drawCluster(count, label, colors) }

    private fun drawCluster(
        count: String,
        label: String,
        colors: PinColors,
    ): MarkerImage {
        val text = measurer.measure(label, style.copy(color = colors.content), layoutDirection = direction, density = density)
        val number = measurer.measure(count, style.copy(color = colors.fill), layoutDirection = direction, density = density)
        val inset = ringWidth
        val pillH = text.size.height + 2 * padV
        // The badge sits inside the pill with half its vertical padding around it: round for one
        // digit, a capsule for more.
        val badgeH = pillH - padV
        val badgeW = maxOf(badgeH, number.size.width + padV)
        val pillW = padV / 2 + badgeW + padV + text.size.width + padH
        val dotOuter = dotRadius + ringWidth
        val width = pillW + 2 * inset
        val height = stack + inset + pillH + inset + stemHeight + 2 * dotOuter
        val bitmap = ImageBitmap(ceil(width).toInt(), ceil(height).toInt())
        val centerX = bitmap.width / 2f
        val pillTop = stack + inset
        val dotCenterY = pillTop + pillH + inset + stemHeight + dotOuter
        val rtl = direction == LayoutDirection.Rtl

        // Laid out from the reading start: x measured from the start edge, mirrored in Arabic.
        fun fromStart(
            x: Float,
            w: Float,
        ) = if (rtl) width - x - w else x
        draw(bitmap) {
            val corner = CornerRadius(pillH / 2)
            // The pin behind: narrower, its top edge showing above the front one.
            val backW = pillW - 2 * padH
            drawRoundRect(ring, Offset((width - backW) / 2 - inset, 0f), Size(backW + 2 * inset, pillH), CornerRadius(pillH / 2 + inset))
            drawRoundRect(colors.fill, Offset((width - backW) / 2, inset), Size(backW, pillH - inset), corner)
            drawRect(colors.fill, Offset(centerX - stemWidth / 2, pillTop + pillH), Size(stemWidth, inset + stemHeight))
            drawCircle(ring, dotOuter, Offset(centerX, dotCenterY))
            drawCircle(colors.fill, dotRadius, Offset(centerX, dotCenterY))
            drawRoundRect(ring, Offset(0f, pillTop - inset), Size(width, pillH + 2 * inset), CornerRadius(pillH / 2 + inset))
            drawRoundRect(colors.fill, Offset(inset, pillTop), Size(pillW, pillH), corner)
            colors.outline?.let { drawRoundRect(it, Offset(inset, pillTop), Size(pillW, pillH), corner, style = Stroke(hairline)) }
            val badgeX = fromStart(inset + padV / 2, badgeW)
            val badgeY = pillTop + padV / 2
            drawRoundRect(colors.content, Offset(badgeX, badgeY), Size(badgeW, badgeH), CornerRadius(badgeH / 2))
            drawText(
                number,
                topLeft = Offset(badgeX + (badgeW - number.size.width) / 2, badgeY + (badgeH - number.size.height) / 2),
            )
            drawText(text, topLeft = Offset(fromStart(inset + padV / 2 + badgeW + padV, text.size.width.toFloat()), pillTop + padV))
        }
        return MarkerImage(bitmap, anchorX = .5f, anchorY = dotCenterY / bitmap.height)
    }

    /** Draws [block] into [bitmap], [scale]d from its top-left corner (the picture is sized for it). */
    private fun draw(
        bitmap: ImageBitmap,
        scale: Float = 1f,
        block: DrawScope.() -> Unit,
    ) {
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(density, direction, Canvas(bitmap), size) { scale(scale, pivot = Offset.Zero) { block() } }
    }
}

/** The colours of the map's markers, all from the theme. */
@Immutable
internal data class MapPalette(
    val tints: Map<Tint, PinColors>,
    val soldOut: PinColors,
    /** A cluster of pins (M5-M3): neutral, so it is not read as one more trip's tone. */
    val cluster: PinColors,
) {
    /**
     * A pin in the contract's `Tone`, through core:catalog's [toneTint] (the one `Tone` mapping, shared
     * with the trip page and Home's category tiles, M4-M1c); one this build does not know is teal.
     */
    fun tone(tone: String?): PinColors = tints.getValue(toneTint(tone))
}

/**
 * Solid pins, dark fill and light label, as the handoff draws them on the map (teal for the water,
 * a dark coral for the village). Each tone takes its tint's text colour for the fill
 * and its container for the label, the badge pairing turned inside out, so every tone stays readable
 * on a pale map. The coral tint is the coral *container* family only: coral itself is for actions
 * (mobile rule 3). Sold out is grey with an outline.
 */
@Composable
internal fun rememberMapPalette(): MapPalette {
    val c = MaterialTheme.colorScheme
    // Read here, not in `remember`: a tint's colours are the theme's, read in composition.
    val tints = Tint.entries.associateWith { it.colors() }
    return remember(c, tints) {
        MapPalette(
            tints = tints.mapValues { (_, tint) -> PinColors(fill = tint.content, content = tint.container) },
            soldOut = PinColors(c.surfaceContainer, c.onSurfaceVariant, outline = c.outline),
            cluster = PinColors(fill = c.inverseSurface, content = c.inverseOnSurface),
        )
    }
}
