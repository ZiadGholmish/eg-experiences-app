package eg.seero.feature.map.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.feature.map.presentation.GeoPoint
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The map without a map: [scene]'s markers on a plain ground, framed on its camera's bounds.
 * Drawn when the device has no Maps API key (a checkout without one still runs, "pins on a blank
 * map"), and by the screenshot tests, where neither Google map can run. It projects as the Google
 * maps do (Web Mercator, Google's zoom: [cameraToFit]), so it reports the same zoom to
 * [TripMapEvents.onCameraIdle] and the pins group on it as they would on a real map (M5-M3).
 *
 * Pins are tappable, the ground clears the selection, like the real map. As on the real maps, the
 * chrome's space is read when the map is framed, not on every change: the card opening over the map
 * does not move the pins (M4-M9). The selected pin springs to its grown size ([animatedPinScale]), a
 * picked pin its card would cover is panned clear of it ([PinReveal]), and a tapped cluster is zoomed
 * in on ([clusterCamera], M5-M3: at once, this map has no camera animation; it stands in for the real
 * ones only without a key and in tests).
 */
@Composable
internal fun TripMapCanvas(
    scene: TripMapScene,
    events: TripMapEvents,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val ground = mapGround()
    val noRipple = remember { MutableInteractionSource() }
    // Left/top, not start: a map has no reading direction, so nothing on it mirrors in Arabic.
    BoxWithConstraints(
        contentAlignment = AbsoluteAlignment.TopLeft,
        modifier =
            modifier
                .fillMaxSize()
                .clipToBounds()
                .background(ground)
                .clickable(interactionSource = noRipple, indication = null, onClick = events.onMapClick),
    ) {
        val width = maxWidth.value
        val height = maxHeight.value
        val edge = scene.camera.edgePaddingPx / density.density
        // Framed once, as the platform maps are created framed: the screen creates the map once its
        // chrome is measured, and a map is never re-framed while it stands (M4-M9; a new read of the
        // map comes with a new map), so no key (M4-M9 review #17). The chrome is read with the camera and
        // kept with it: the card opening or closing changes the padding but moves nothing on the map.
        val framing =
            remember {
                val insets = contentPadding.toInsets(direction)
                mutableStateOf(CanvasCamera(cameraToFit(scene.camera.bounds, width, height, insets, edge), insets))
            }
        // A cluster tap (M5-M3) zooms in, framed in the chrome as it is then; a request already there
        // when this map was created was acted on by the map before it.
        val handled = remember { CanvasHandled(clusterZoom = scene.clusterZoom) }
        LaunchedEffect(scene.clusterZoom) {
            val request = scene.clusterZoom
            if (request != null && request != handled.clusterZoom) {
                handled.clusterZoom = request
                val insets = contentPadding.toInsets(direction)
                framing.value = CanvasCamera(clusterCamera(request.bounds, width, height, insets, edge, framing.value.pose.zoom), insets)
            }
        }
        // The zoom the pins are grouped for, once framed and after every zoom.
        val idle by rememberUpdatedState(events.onCameraIdle)
        val camera = framing.value
        LaunchedEffect(camera) { idle(camera.pose.zoom) }

        val projection =
            Projection(camera.pose, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), camera.insets, density.density)
        // How far the content has been panned up to keep a picked pin clear of its card; a new camera
        // starts it over, as on the platform maps, which pan by the same rule ([shouldReveal]).
        val pan = remember(camera) { Animatable(0f) }
        val heightPx = constraints.maxHeight.toFloat()
        val panSpec = seeroTween<Float>()
        LaunchedEffect(scene.reveal, pan) {
            val reveal = scene.reveal
            if (reveal != null && shouldReveal(reveal, handled.reveal)) {
                val shift =
                    revealShift(
                        projection.toScreen(reveal.point).y - pan.value,
                        heightPx,
                        reveal.cardHeightPx.toFloat(),
                        reveal.clearancePx,
                    )
                if (shift > 0f) {
                    handled.reveal = reveal
                    pan.animateTo(pan.value + shift, panSpec)
                }
            }
            handled.reveal = reveal
        }
        val at = { point: GeoPoint -> projection.toScreen(point) - Offset(0f, pan.value) }

        scene.markers.forEach { marker ->
            key(marker.id) {
                CanvasMarker(marker, at(marker.point), scene.motion, events)
            }
        }
    }
}

/**
 * The map's plain ground: what the plain-ground map draws on, and what both Google maps show until
 * their tiles arrive (M4-M9: a calm placeholder, not the SDK's own grey or a flash of the world).
 */
@Composable
@ReadOnlyComposable
internal fun mapGround(): Color = SeeroTheme.colors.surfaceDim

/** One marker, its anchor on [at], scaled about the anchor while the selected pin grows. */
@Composable
private fun CanvasMarker(
    marker: MapMarker,
    at: Offset,
    motion: Boolean,
    events: TripMapEvents,
) {
    val bitmap = marker.image.bitmap
    val topLeft =
        IntOffset(
            (at.x - bitmap.width * marker.image.anchorX).roundToInt(),
            (at.y - bitmap.height * marker.image.anchorY).roundToInt(),
        )
    val scale = animatedPinScale(marker, motion)
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier =
            Modifier
                .zIndex(marker.zIndex)
                .absoluteOffset { topLeft }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(marker.image.anchorX, marker.image.anchorY)
                }.semantics { contentDescription = marker.description }
                .then(
                    if (marker.clickable) {
                        Modifier.clickable(role = Role.Button) {
                            val cluster = marker.zoomTo
                            if (cluster != null) events.onClusterClick(cluster) else events.onPinClick(marker.id)
                        }
                    } else {
                        Modifier
                    },
                ),
    )
}

/** Where the canvas's camera stands, and the chrome's space ([insets], dp) it was framed in. */
private data class CanvasCamera(
    val pose: CameraPose,
    val insets: MapInsets,
)

/** The requests the canvas last acted on; not state, nothing redraws on them. */
private class CanvasHandled(
    var clusterZoom: ClusterZoom?,
) {
    var reveal: PinReveal? = null
}

/** The chrome's space, in dp (physical sides: the map has no reading direction). */
private fun PaddingValues.toInsets(direction: LayoutDirection) =
    MapInsets(
        left = calculateLeftPadding(direction).value,
        top = calculateTopPadding().value,
        right = calculateRightPadding(direction).value,
        bottom = calculateBottomPadding().value,
    )

/**
 * Lat/lng to pixels as a Google map draws them at [pose] (Web Mercator, [WORLD_SIZE_AT_ZOOM_0] dp
 * at zoom 0): the target in the middle of the area [insets] (dp) leave free in a [width] x [height]
 * pixel map.
 */
private class Projection(
    pose: CameraPose,
    width: Float,
    height: Float,
    insets: MapInsets,
    private val density: Float,
) {
    private val world = WORLD_SIZE_AT_ZOOM_0 * 2.0.pow(pose.zoom.toDouble()) * density
    private val targetX = mercatorX(pose.target.lng)
    private val targetY = mercatorY(pose.target.lat)
    private val centerX = (insets.left * density + (width - (insets.left + insets.right) * density) / 2)
    private val centerY = (insets.top * density + (height - (insets.top + insets.bottom) * density) / 2)

    fun toScreen(p: GeoPoint): Offset =
        Offset(
            x = centerX + ((mercatorX(p.lng) - targetX) * world).toFloat(),
            // Mercator's y grows southwards, as the screen's does.
            y = centerY + ((mercatorY(p.lat) - targetY) * world).toFloat(),
        )
}
