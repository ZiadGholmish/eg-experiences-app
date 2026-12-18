package eg.seero.feature.map.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.map.data.TripMapRepository
import eg.seero.feature.map.model.MapPinDto
import eg.seero.feature.map.model.TripMapDto
import eg.seero.feature.map.presentation.components.ClusterZoom
import eg.seero.feature.map.presentation.components.GeoBounds
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The map screen (M4-M2).
 *
 * [selectedSlug] is the pin whose card is open. [camera] is the framing the map should show: every
 * pin, asked for once per read of the map (on load, and after a Retry that reads it). Picking a pin
 * never re-frames the map (M4-M9; the "Show the drive" and "All trips" toggles were removed by user
 * decision 2026-10-12).
 *
 * M5-M3: [zoom] is the zoom the map last came to rest at (null before it first reports one); pins
 * whose pictures would overlap there are drawn as one cluster. [clusterZoom] is the latest cluster
 * tapped, for the map to zoom in on.
 */
internal data class TripMapUiState(
    val loading: Boolean = true,
    val error: AppError? = null,
    val map: TripMapDto? = null,
    val selectedSlug: String? = null,
    val camera: CameraRequest = CameraRequest(id = 0),
    val zoom: Float? = null,
    val clusterZoom: ClusterZoom? = null,
) {
    val selectedPin: MapPinDto? get() = selectedSlug?.let { slug -> map?.pins?.firstOrNull { it.slug == slug } }

    /** Loaded, and nothing to pin. */
    val isEmpty: Boolean get() = map != null && map.pins.isEmpty()
}

/** A request to frame every pin (one per read of the map); a new [id] is a new request. */
internal data class CameraRequest(
    val id: Int,
)

/** Reads `GET /trips/map` once per opening: seat counts are hints, so the map never outlives its screen. */
internal class TripMapViewModel(
    private val repository: TripMapRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TripMapUiState())
    val uiState: StateFlow<TripMapUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** Cluster zoom requests so far: each tap is a new one, even on the same cluster after a reload. */
    private var clusterZooms = 0

    init {
        load()
    }

    /** Retry after an error. A tap while a read is already running is ignored, so a burst sends one request. */
    fun retry() {
        if (loadJob?.isActive == true) return
        load()
    }

    /** A pin was tapped: its card opens. The map is not re-framed. */
    fun selectPin(slug: String) {
        _uiState.update { state ->
            if (state.map?.pins?.none { it.slug == slug } != false) return@update state
            state.copy(selectedSlug = slug)
        }
    }

    /**
     * A cluster was tapped (M5-M3): the map zooms in on its pins' [bounds]. Any open card goes first, as
     * on a tap on the map itself, so the zoom frames them above the legend, not above a card about
     * another trip.
     */
    fun zoomToCluster(bounds: GeoBounds) {
        clusterZooms++
        _uiState.update { it.copy(selectedSlug = null, clusterZoom = ClusterZoom(id = clusterZooms, bounds = bounds)) }
    }

    /** The map came to rest at [zoom] (M5-M3): the pins are grouped again for it. */
    fun onCameraIdle(zoom: Float) {
        _uiState.update { it.copy(zoom = zoom) }
    }

    /** The map itself (not a pin) or the card's close button: the card goes. */
    fun clearSelection() {
        _uiState.update { it.copy(selectedSlug = null) }
    }

    private fun load() {
        loadJob =
            viewModelScope.launch {
                _uiState.update { it.copy(loading = true, error = null) }
                when (val result = repository.tripMap()) {
                    is AppResult.Success ->
                        _uiState.update {
                            // A fresh read starts framed on every pin, as on first open.
                            it.copy(loading = false, map = result.data, selectedSlug = null, clusterZoom = null).requestCamera()
                        }

                    is AppResult.Failure -> _uiState.update { it.copy(loading = false, error = result.error) }
                }
            }
    }

    private fun TripMapUiState.requestCamera() = copy(camera = CameraRequest(camera.id + 1))
}

/** The points the camera frames: every pin. */
internal fun TripMapUiState.cameraPoints(): List<GeoPoint> = map?.pins.orEmpty().map { GeoPoint(it.lat, it.lng) }

/** A WGS84 position. */
internal data class GeoPoint(
    val lat: Double,
    val lng: Double,
)
