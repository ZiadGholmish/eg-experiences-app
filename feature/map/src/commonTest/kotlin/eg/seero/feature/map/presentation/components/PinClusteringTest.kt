package eg.seero.feature.map.presentation.components

import eg.seero.core.network.MoneyDto
import eg.seero.feature.map.data.MapFixtures
import eg.seero.feature.map.presentation.GeoPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * M5-M3: pins whose pictures would overlap at the map's zoom are one cluster ([groupPins]), and a tap
 * on a cluster always zooms in ([clusterCamera]) and shows its lowest bookable price ([clusterPrice]).
 * The points follow the seed: three Burullus trips a
 * few kilometres apart, a Red Sea beach and the White Desert.
 */
class PinClusteringTest {
    private val dawn = GeoPoint(31.503, 30.804)
    private val boughaz = GeoPoint(31.586, 30.981)
    private val murals = GeoPoint(31.5905, 30.9905)
    private val beach = GeoPoint(29.6, 32.34)
    private val desert = GeoPoint(27.36, 28.17)
    private val points = listOf(dawn, boughaz, murals, beach, desert)

    /** A price pin's picture, in dp (unit per dp 1): about 80 x 40. */
    private fun group(
        zoom: Float,
        alone: Set<Int> = emptySet(),
        of: List<GeoPoint> = points,
    ) = groupPins(of, zoom, unitPerDp = 1f, boxWidth = PIN_WIDTH, boxHeight = PIN_HEIGHT, alone = alone)

    @Test
    fun `at country zoom the Burullus pins are one cluster - the others stand alone`() {
        val groups = group(COUNTRY_ZOOM)

        assertEquals(setOf(listOf(0, 1, 2), listOf(3), listOf(4)), groups.map { it.members }.toSet())
        val burullus = groups.single { it.isCluster }
        assertEquals(GeoBounds(south = 31.503, west = 30.804, north = 31.5905, east = 30.9905), burullus.bounds)
        // Its marker stands among its pins.
        assertTrue(burullus.center.lat in 31.503..31.5905 && burullus.center.lng in 30.804..30.9905, "${burullus.center}")
    }

    @Test
    fun `a lone pin stands on its own point`() {
        val beachGroup = group(COUNTRY_ZOOM).single { it.members == listOf(3) }

        assertEquals(beach, beachGroup.center)
        assertTrue(!beachGroup.isCluster)
    }

    @Test
    fun `zooming in parts the pins - the far one first`() {
        val groups = group(CITY_ZOOM).map { it.members }.toSet()

        // At zoom 11 Dawn is some 250 dp from the boughaz; the fish market and the murals, a few
        // hundred metres apart, still overlap.
        assertEquals(setOf(listOf(0), listOf(1, 2), listOf(3), listOf(4)), groups)
    }

    @Test
    fun `at the last clustering zoom nothing is grouped - not even pins on the same spot`() {
        val twins = listOf(dawn, dawn, boughaz)

        val groups = group(MAX_CLUSTER_ZOOM, of = twins)

        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), groups.map { it.members })
    }

    @Test
    fun `the picked pin is never part of a cluster`() {
        val groups = group(COUNTRY_ZOOM, alone = setOf(0)).map { it.members }.toSet()

        assertEquals(setOf(listOf(0), listOf(1, 2), listOf(3), listOf(4)), groups)
    }

    @Test
    fun `the same pins group the same whatever order they come in`() {
        val shuffled = listOf(desert, murals, beach, dawn, boughaz)

        val groups = group(COUNTRY_ZOOM, of = shuffled)

        val clusters = groups.filter { it.isCluster }.map { group -> group.members.map { shuffled[it] }.toSet() }
        assertEquals(listOf(setOf(dawn, boughaz, murals)), clusters)
        assertEquals(group(COUNTRY_ZOOM).single { it.isCluster }.center, groups.single { it.isCluster }.center)
    }

    @Test
    fun `a cluster's picture size decides - pixels on a dense screen group as dp do`() {
        val dense = 3f
        val inDp = group(COUNTRY_ZOOM).map { it.members }
        val inPx =
            groupPins(points, COUNTRY_ZOOM, unitPerDp = dense, boxWidth = PIN_WIDTH * dense, boxHeight = PIN_HEIGHT * dense)
                .map { it.members }

        assertEquals(inDp, inPx)
    }

    // ---------- A tap on a cluster ----------

    private val none = MapInsets(0f, 0f, 0f, 0f)

    @Test
    fun `a tap frames the cluster's pins`() {
        val bounds = GeoBounds(south = 31.503, west = 30.804, north = 31.5905, east = 30.9905)

        val pose = clusterCamera(bounds, MAP_WIDTH, MAP_HEIGHT, none, edge = 0f, currentZoom = COUNTRY_ZOOM)

        val fit = cameraToFit(bounds, MAP_WIDTH, MAP_HEIGHT, none, edge = 0f)
        assertEquals(fit, pose)
        assertTrue(pose.zoom > COUNTRY_ZOOM + MIN_CLUSTER_ZOOM_STEP)
    }

    @Test
    fun `a tap always zooms in by at least one level`() {
        // A box wider than the view at this zoom: fitting it alone would zoom out.
        val wide = GeoBounds(south = 22.0, west = 25.0, north = 31.6, east = 35.0)

        val pose = clusterCamera(wide, MAP_WIDTH, MAP_HEIGHT, none, edge = 0f, currentZoom = COUNTRY_ZOOM)

        assertEquals(COUNTRY_ZOOM + MIN_CLUSTER_ZOOM_STEP, pose.zoom)
        assertEquals(cameraToFit(wide, MAP_WIDTH, MAP_HEIGHT, none, edge = 0f).target, pose.target)
    }

    @Test
    fun `pins on one spot zoom no further than the last clustering zoom`() {
        val spot = GeoBounds(south = 31.503, west = 30.804, north = 31.503, east = 30.804)

        val pose = clusterCamera(spot, MAP_WIDTH, MAP_HEIGHT, none, edge = 0f, currentZoom = COUNTRY_ZOOM)

        assertEquals(MAX_CLUSTER_ZOOM, pose.zoom)
        assertEquals(dawn.lat, pose.target.lat, absoluteTolerance = 1e-9)
        assertEquals(dawn.lng, pose.target.lng, absoluteTolerance = 1e-9)
    }

    // ---------- A cluster's price ----------

    @Test
    fun `a cluster shows its lowest price - among the trips still bookable`() {
        val members =
            listOf(
                MapFixtures.pin("a", 31.5, 30.8, amount = 450),
                MapFixtures.pin("cheap-but-full", 31.5, 30.8, amount = 120, soldOut = true),
                MapFixtures.pin("b", 31.5, 30.8, amount = 380),
            )

        assertEquals(ClusterPrice(MoneyDto(380, "EGP"), allSoldOut = false), clusterPrice(members))
    }

    @Test
    fun `a cluster of sold-out trips only is grey - from the lowest of them`() {
        val members =
            listOf(
                MapFixtures.pin("a", 31.5, 30.8, amount = 2900, soldOut = true),
                MapFixtures.pin("b", 31.5, 30.8, amount = 1800, soldOut = true),
            )

        assertEquals(ClusterPrice(MoneyDto(1800, "EGP"), allSoldOut = true), clusterPrice(members))
    }

    @Test
    fun `a cluster compares exact piastres - not the rounded pounds`() {
        // M3-M15: both round to 450 whole pounds; only the piastres say which is cheaper.
        val cheaper = MoneyDto(amount = 450, currencyCode = "EGP", amountPiastres = 44_960)
        val members =
            listOf(
                MapFixtures.pin("a", 31.5, 30.8).copy(price = MoneyDto(amount = 450, currencyCode = "EGP", amountPiastres = 45_040)),
                MapFixtures.pin("b", 31.5, 30.8).copy(price = cheaper),
            )

        assertEquals(ClusterPrice(cheaper, allSoldOut = false), clusterPrice(members))
    }

    private companion object {
        const val PIN_WIDTH = 80f
        const val PIN_HEIGHT = 40f

        /** About all of Egypt's north in a phone-sized map. */
        const val COUNTRY_ZOOM = 5.5f

        /** A city across the map. */
        const val CITY_ZOOM = 11f
        const val MAP_WIDTH = 330f
        const val MAP_HEIGHT = 560f
    }
}
