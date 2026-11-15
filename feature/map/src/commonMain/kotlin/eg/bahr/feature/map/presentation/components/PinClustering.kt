package eg.bahr.feature.map.presentation.components

import androidx.compose.runtime.Immutable
import eg.bahr.feature.map.presentation.GeoPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/*
 * Marker clustering (M5-M3): at country zoom the Delta's and Fayoum's pins sit on top of each other, so
 * pins whose pictures would overlap are drawn as one cluster (its count and lowest price), and a tap on
 * it zooms in until they come apart.
 *
 * Done here, in common code, rather than with Google's utility libraries (maps-compose-utils'
 * `Clustering` on Android, Google-Maps-iOS-Utils' `GMUClusterManager` on iOS): neither is
 * multiplatform, so the two platforms would group by two algorithms and draw clusters two ways, and
 * the grouping could not be tested in common code. One rule here groups the same on both maps and on
 * the plain-ground canvas, and the pictures stay [MarkerPainter]'s. A catalogue-sized map (tens of
 * pins) needs no spatial index.
 */

/**
 * One marker's worth of pins: [members] are indices into the pins given to [groupPins], in their
 * order. [center] is where its marker stands (the middle of its pins, on the map's own projection);
 * [bounds] is the box around its pins, with no minimum size (a tap fits it, [clusterCamera]).
 */
internal data class PinGroup(
    val members: List<Int>,
    val center: GeoPoint,
    val bounds: GeoBounds,
) {
    val isCluster: Boolean get() = members.size > 1
}

/** A request to zoom in on a tapped cluster's [bounds] (M5-M3); a new [id] is a new request. */
@Immutable
internal data class ClusterZoom(
    val id: Int,
    val bounds: GeoBounds,
)

/**
 * Groups [points] the way they would be drawn at [zoom]: two pins whose pictures (at most [boxWidth] x
 * [boxHeight], in the same unit as [unitPerDp] makes a dp: pixels on Android) would overlap share a
 * group. Greedy and deterministic, like Google's own distance-based clustering: the northernmost pin
 * not yet grouped takes every ungrouped pin within one picture's width and height of it, and so on.
 * North first (then west), not the server's order, so the same pins group the same whatever order
 * they arrive in.
 *
 * The pins in [alone] are never grouped (the picked pin: its card must point at a pin, not a cluster).
 * At [MAX_CLUSTER_ZOOM] and above nothing is grouped, so zooming in always ends with every pin on its
 * own, even two at the very same spot.
 */
internal fun groupPins(
    points: List<GeoPoint>,
    zoom: Float,
    unitPerDp: Float,
    boxWidth: Float,
    boxHeight: Float,
    alone: Set<Int> = emptySet(),
): List<PinGroup> {
    if (zoom >= MAX_CLUSTER_ZOOM) return points.indices.map { single(points, it) }
    val world = WORLD_SIZE_AT_ZOOM_0 * 2.0.pow(zoom.toDouble()) * unitPerDp
    val xs = points.map { mercatorX(it.lng) * world }
    val ys = points.map { mercatorY(it.lat) * world }
    val order = points.indices.sortedWith(compareByDescending<Int> { points[it].lat }.thenBy { points[it].lng })
    val grouped = BooleanArray(points.size)
    val groups = mutableListOf<PinGroup>()
    for (seed in order) {
        if (grouped[seed]) continue
        grouped[seed] = true
        if (seed in alone) {
            groups += single(points, seed)
            continue
        }
        val members = mutableListOf(seed)
        for (other in order) {
            if (grouped[other] || other in alone) continue
            if (abs(xs[other] - xs[seed]) < boxWidth && abs(ys[other] - ys[seed]) < boxHeight) {
                grouped[other] = true
                members += other
            }
        }
        groups += group(points, members.sorted(), xs, ys, world)
    }
    return groups
}

private fun single(
    points: List<GeoPoint>,
    i: Int,
): PinGroup {
    val p = points[i]
    return PinGroup(listOf(i), p, GeoBounds(p.lat, p.lng, p.lat, p.lng))
}

private fun group(
    points: List<GeoPoint>,
    members: List<Int>,
    xs: List<Double>,
    ys: List<Double>,
    world: Double,
): PinGroup {
    if (members.size == 1) return single(points, members.first())
    // The middle on the map's own (Mercator) projection, so the marker sits among its pins as drawn.
    val x = members.sumOf { xs[it] } / members.size / world
    val y = members.sumOf { ys[it] } / members.size / world
    val center = GeoPoint(lat = latitudeAt(y), lng = x * FULL_TURN_DEGREES - HALF_TURN_DEGREES)
    val bounds =
        GeoBounds(
            south = members.minOf { points[it].lat },
            west = members.minOf { points[it].lng },
            north = members.maxOf { points[it].lat },
            east = members.maxOf { points[it].lng },
        )
    return PinGroup(members, center, bounds)
}

/**
 * Where a tap on a cluster takes the camera: its pins' box framed inside the map's chrome ([insets])
 * and [edge] ([cameraToFit]), and in any case at least [MIN_CLUSTER_ZOOM_STEP] closer than
 * [currentZoom], up to [MAX_CLUSTER_ZOOM]. So every tap zooms in, and a few taps at most reach the
 * zoom where nothing is grouped: a cluster always comes apart, even one whose pins share a spot
 * (whose box alone would zoom to street level).
 */
internal fun clusterCamera(
    bounds: GeoBounds,
    width: Float,
    height: Float,
    insets: MapInsets,
    edge: Float,
    currentZoom: Float,
): CameraPose {
    val fit = cameraToFit(bounds, width, height, insets, edge)
    val zoom = max(fit.zoom, currentZoom + MIN_CLUSTER_ZOOM_STEP).coerceAtMost(MAX_CLUSTER_ZOOM)
    return CameraPose(fit.target, zoom)
}

/** Google's zoom 16, a few streets: from here on every pin is drawn on its own. */
internal const val MAX_CLUSTER_ZOOM = 16f

/** A tap on a cluster zooms in by at least this much (one level: twice as close). */
internal const val MIN_CLUSTER_ZOOM_STEP = 1f

private const val HALF_TURN_DEGREES = 180.0
private const val FULL_TURN_DEGREES = 360.0
