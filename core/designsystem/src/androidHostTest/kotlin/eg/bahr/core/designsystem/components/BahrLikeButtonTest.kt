package eg.bahr.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import eg.bahr.core.common.locale.AppLanguage
import eg.bahr.core.designsystem.theme.BahrLocale
import eg.bahr.core.designsystem.theme.BahrMotion
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.localization.ProvideAppLanguage
import eg.bahr.core.testing.ANIMATION_SETTLE_MARGIN_MILLIS
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * MP-M4: the like pill's rolling count, its stable width and its touch target.
 *
 * While a digit rolls its slot holds two texts, the leaving digit and the new one, so the digit texts on screen mid-roll
 * are the new count's plus one per rolling digit. Which way they roll is read from where the two sit: rolling up (a
 * rising count) the new digit is below the leaving one, rolling down above it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class BahrLikeButtonTest {
    @get:Rule
    val compose = createComposeRule()

    private var count by mutableIntStateOf(0)
    private var liked by mutableStateOf(false)
    private var toggles = 0
    private var photoTaps = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun `12 to 13 rolls the last digit only, upwards`() {
        show(12)
        count = 13
        midRoll()
        assertEquals(listOf("1", "2", "3"), digits().map { it.first }.sorted())
        assertTrue(offsetOf("3") > offsetOf("2"), "the 3 comes up from below the leaving 2: ${digits()}")
        settle()
        assertEquals(listOf("1", "3"), digits().map { it.first }.sorted())
    }

    @Test
    fun `19 to 20 rolls both digits up`() {
        show(19)
        count = 20
        midRoll()
        assertEquals(listOf("0", "1", "2", "9"), digits().map { it.first }.sorted())
        assertTrue(offsetOf("0") > offsetOf("9"), "9 → 0 still rolls up, the count rose: ${digits()}")
        assertTrue(offsetOf("2") > offsetOf("1"), "${digits()}")
    }

    @Test
    fun `13 to 12 rolls down, as a refused like rolls back`() {
        show(13, liked = true)
        count = 12
        liked = false
        midRoll()
        assertTrue(offsetOf("2") < offsetOf("3"), "the 2 comes down from above the leaving 3: ${digits()}")
        settle()
        assertEquals(listOf("1", "2"), digits().map { it.first }.sorted())
    }

    @Test
    fun `under reduce motion the count changes at once`() {
        show(12, reducedMotion = true)
        count = 13
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("1", "3"), digits().map { it.first }.sorted())
    }

    @Test
    fun `the pill keeps its width from no likes to 99, liked or not`() {
        compose.mainClock.autoAdvance = true
        show(0)
        val widths =
            listOf(0 to false, 1 to true, 9 to false, 10 to true, 99 to true).map { (n, isLiked) ->
                count = n
                liked = isLiked
                compose.waitForIdle()
                width()
            }
        assertEquals(1, widths.distinct().size, "widths $widths")
        count = 100
        compose.waitForIdle()
        assertTrue(width() > widths.first(), "past 99 the pill grows")
    }

    @Test
    fun `it reads as one label with the count, whatever is rolling`() {
        show(12)
        count = 13
        midRoll()
        compose
            .onNodeWithTag(LIKE_BUTTON_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Like, 13 likes")))
    }

    /**
     * The hero's pill is drawn 44dp tall over the trip page's tappable photos; a touch just above it, within the 48dp
     * target, toggles the like and does not reach the photo underneath.
     */
    @Test
    fun `the hero's touch target reaches 48dp over a tappable photo`() {
        compose.mainClock.autoAdvance = true
        show(12, size = BahrLikeButton.Size.Hero)
        compose.onNodeWithTag(LIKE_BUTTON_TAG).performTouchInput {
            // The tagged node is the 48dp target, the 44dp pill drawn 2dp inside it: 1.5dp in is outside the pill.
            click(Offset(centerX, OUTSIDE.toPx()))
        }
        compose.waitForIdle()
        assertEquals(1 to 0, toggles to photoTaps, "(likes, photo taps)")
        val target =
            compose
                .onNodeWithTag(LIKE_BUTTON_TAG)
                .fetchSemanticsNode()
                .size.height
        assertEquals(with(compose.density) { BahrSize.touchTarget.roundToPx() }, target, "the target's height")
    }

    private fun show(
        count: Int,
        liked: Boolean = false,
        reducedMotion: Boolean = false,
        size: BahrLikeButton.Size = BahrLikeButton.Size.Card,
    ) {
        this.count = count
        this.liked = liked
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                BahrTheme(locale = BahrLocale.English, reducedMotion = reducedMotion) {
                    Box(Modifier.padding(CANVAS_PADDING)) {
                        // A photo under the pill that opens on a tap, as the trip page's do.
                        Box(Modifier.matchParentSize().clickable { photoTaps++ })
                        BahrLikeButton(
                            props =
                                BahrLikeButton.Props(
                                    liked = this@BahrLikeButtonTest.liked,
                                    count = this@BahrLikeButtonTest.count,
                                    size = size,
                                    onToggle = { toggles++ },
                                ),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun midRoll() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        repeat(MID_ROLL_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(BahrMotion.Medium.toLong() + ANIMATION_SETTLE_MARGIN_MILLIS)
        compose.waitForIdle()
    }

    private fun width(): Int =
        compose
            .onNodeWithTag(LIKE_BUTTON_TAG)
            .fetchSemanticsNode()
            .size.width

    /**
     * The digit texts inside the pill, each with how far its middle sits from the pill's middle (negative above). Bounds
     * are clipped to the slot, so a digit sliding out shows as its visible part, whose middle still moves its way.
     */
    private fun digits(): List<Pair<String, Float>> {
        val middle =
            compose
                .onNodeWithTag(LIKE_BUTTON_TAG)
                .fetchSemanticsNode()
                .boundsInRoot.center.y
        return compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .mapNotNull { node ->
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: return@mapNotNull null
                text.takeIf { DIGIT.matches(it) }?.let { it to node.boundsInRoot.center.y - middle }
            }.sortedBy { it.second }
    }

    /** How far [digit] sits from the pill's middle, vertically: negative above, positive below. */
    private fun offsetOf(digit: String): Float {
        val found = digits().filter { it.first == digit }
        assertEquals(1, found.size, "$digit is on screen once: ${digits()}")
        return found.single().second
    }

    private companion object {
        val DIGIT = Regex("""\d""")
        val CANVAS_PADDING = 24.dp
        val OUTSIDE = 1.5.dp
        const val MID_ROLL_FRAMES = 3
    }
}
