package eg.seero.feature.map.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.departure_sold_out
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.map_cluster_description
import eg.seero.core.localization.generated.resources.map_cluster_from
import eg.seero.core.localization.generated.resources.trips_count
import eg.seero.core.network.MoneyDto
import eg.seero.feature.map.model.MapPinDto
import eg.seero.feature.map.presentation.GeoPoint
import eg.seero.feature.map.presentation.TripMapUiState
import eg.seero.feature.map.presentation.cameraPoints
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The state as the map draws it: pins (in their tone, grey when sold out, ringed and grown when
 * selected) and where the camera goes. M5-M3: at the zoom the map last rested at, pins whose pictures
 * would overlap are one cluster marker instead ([groupPins]); the picked pin always stands alone.
 * Pictures are drawn again only when what they show changes. Null until the map has pins.
 */
@Composable
internal fun rememberTripMapScene(state: TripMapUiState): TripMapScene? {
    val data = state.map ?: return null
    val painter = rememberMarkerPainter()
    val palette = rememberMapPalette()
    val arabic = SeeroTheme.locale.isArabic
    val density = LocalDensity.current

    val prices = data.pins.map { SeeroFormat.money(it.price.amount, it.price.amountPiastres, it.price.currencyCode, arabic) }
    val pinImages =
        remember(data.pins, prices, state.selectedSlug, painter, palette) {
            data.pins.mapIndexed { i, pin ->
                val colors = if (pin.isSoldOut) palette.soldOut else palette.tone(pin.tone)
                val selected = pin.slug == state.selectedSlug
                // The selected pin is drawn grown, so it stays sharp at its full size (M4-M9).
                painter.pin(prices[i], colors, selected = selected, scale = if (selected) SeeroMotion.PinSelectedScale else 1f)
            }
        }
    val soldOutWord = stringResource(Res.string.departure_sold_out)
    val pins =
        data.pins.mapIndexed { i, pin ->
            val selected = pin.slug == state.selectedSlug
            val named = stringResource(Res.string.format_pair, pin.title, prices[i])
            MapMarker(
                id = pin.slug,
                point = GeoPoint(pin.lat, pin.lng),
                image = pinImages[i],
                // The open card's pin above the others; a sold-out one under the bookable ones.
                zIndex =
                    if (selected) {
                        Z_SELECTED
                    } else if (pin.isSoldOut) {
                        Z_SOLD_OUT
                    } else {
                        Z_PIN
                    },
                clickable = true,
                description = if (pin.isSoldOut) stringResource(Res.string.format_pair, named, soldOutWord) else named,
                growFrom = if (selected) 1f / SeeroMotion.PinSelectedScale else 1f,
            )
        }

    val markers = clustered(state, pins, painter, palette, density.density)

    val bounds = GeoBounds.around(state.cameraPoints()) ?: return null
    // The camera frames the points the pins stand on; a pin's picture rises above its point, so the
    // tallest one is kept inside the frame too, or a pin at the top edge is cut off. Taken at its grown
    // size, whichever pin is picked, so a picked pin at the top is not cut either, and picking a pin
    // does not change the frame (M4-M9, nothing under the card moves).
    val tallest = pins.maxOfOrNull { (it.image.bitmap.height * it.growFrom * SeeroMotion.PinSelectedScale).roundToInt() } ?: 0
    val camera =
        MapCamera(
            id = state.camera.id,
            bounds = bounds,
            edgePaddingPx = with(density) { SeeroSpacing.lg.roundToPx() } + tallest,
        )
    return TripMapScene(
        markers = markers,
        camera = camera,
        motion = !SeeroTheme.reducedMotion,
        zoom = state.zoom,
        clusterZoom = state.clusterZoom,
    )
}

/**
 * [pins] grouped for the map's zoom (M5-M3): each lone pin as it is, each group of overlapping pins as
 * one cluster marker. Before the map has reported a zoom, every pin as it is.
 *
 * A cluster shows how many trips it holds and the lowest price among them ([clusterPrice]).
 */
@Composable
private fun clustered(
    state: TripMapUiState,
    pins: List<MapMarker>,
    painter: MarkerPainter,
    palette: MapPalette,
    density: Float,
): List<MapMarker> {
    val data = state.map ?: return pins
    val zoom = state.zoom ?: return pins
    val selected = data.pins.indexOfFirst { it.slug == state.selectedSlug }
    // Two pins overlap when they are closer than one picture's width across and height down.
    val unselected = pins.filterIndexed { i, _ -> i != selected }
    val boxWidth = unselected.maxOfOrNull { it.image.bitmap.width }?.toFloat() ?: 0f
    val boxHeight = unselected.maxOfOrNull { it.image.bitmap.height }?.toFloat() ?: 0f
    val groups =
        remember(pins, zoom, selected, boxWidth, boxHeight, density) {
            val alone = if (selected >= 0) setOf(selected) else emptySet()
            groupPins(pins.map { it.point }, zoom, density, boxWidth, boxHeight, alone)
        }
    val arabic = SeeroTheme.locale.isArabic
    return groups.map { group ->
        if (!group.isCluster) return@map pins[group.members.first()]
        val members = group.members.map { data.pins[it] }
        val from = clusterPrice(members)
        val price = SeeroFormat.money(from.price.amount, from.price.amountPiastres, from.price.currencyCode, arabic)
        val count = members.size
        val trips = pluralStringResource(Res.plurals.trips_count, count, count)
        MapMarker(
            // Named by its pins, so the same cluster keeps its marker while the map pans.
            id = CLUSTER_ID_PREFIX + members.joinToString(CLUSTER_ID_SEPARATOR) { it.slug },
            point = group.center,
            image =
                painter.cluster(
                    count = count.toString(),
                    label = stringResource(Res.string.map_cluster_from, price),
                    colors = if (from.allSoldOut) palette.soldOut else palette.cluster,
                ),
            zIndex = Z_CLUSTER,
            clickable = true,
            description = stringResource(Res.string.map_cluster_description, trips, price),
            zoomTo = group.bounds,
        )
    }
}

/**
 * The price a cluster of [members] (at least one) shows ("From …"), and whether it is drawn in the
 * sold-out grey: the lowest among its bookable trips, or among all of them when every one is sold
 * out ([allSoldOut]). Only amounts in the first one's currency are compared (a comparison, not
 * arithmetic: the server's amount is shown as it comes).
 */
internal fun clusterPrice(members: List<MapPinDto>): ClusterPrice {
    val bookable = members.filterNot { it.isSoldOut }
    val pool = bookable.ifEmpty { members }
    val currency = pool.first().price.currencyCode
    val cheapest = pool.filter { it.price.currencyCode == currency }.minBy { it.price.exactPiastres }
    return ClusterPrice(cheapest.price, allSoldOut = bookable.isEmpty())
}

/** What [clusterPrice] picks. */
internal data class ClusterPrice(
    val price: MoneyDto,
    val allSoldOut: Boolean,
)

internal val MapPinDto.isSoldOut: Boolean get() = nextDeparture?.soldOut == true

private const val Z_SOLD_OUT = 0f
private const val Z_PIN = 1f
private const val Z_CLUSTER = 1.5f
private const val Z_SELECTED = 2f
private const val CLUSTER_ID_PREFIX = "cluster:"
private const val CLUSTER_ID_SEPARATOR = ","
