package eg.seero.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.ANIMATION_SETTLE_MARGIN_MILLIS
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * MP-M4: the like pill's rolling count and its touch target; MP-M6: its width, which hugs the heart and the count and
 * animates with the roll (round at 0).
 *
 * While a digit rolls its slot holds two texts, the leaving digit and the new one, so the digit texts on screen mid-roll
 * are the new count's plus one per rolling digit. Which way they roll is read from where the two sit: rolling up (a
 * rising count) the new digit is below the leaving one, rolling down above it.
 */
@RunWith(RobolectricTestRunner::class)
// Native graphics: text is measured with real fonts, which the widths below depend on (legacy graphics measures digits
// at about zero width).
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
open class SeeroLikeButtonTest {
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
    fun `the pill's width follows the count, liked or not`() {
        compose.mainClock.autoAdvance = true
        show(0)
        val widths =
            listOf(0 to false, 1 to true, 9 to false, 10 to true, 99 to true, 100 to false).associate { (n, isLiked) ->
                count = n
                liked = isLiked
                compose.waitForIdle()
                n to pill().width
            }
        assertTrue(widths.getValue(0) < widths.getValue(1), "a first like grows the circle into a pill: $widths")
        assertEquals(widths.getValue(1), widths.getValue(9), "one digit, one width (tabular digits): $widths")
        assertTrue(widths.getValue(9) < widths.getValue(10), "a second digit widens it: $widths")
        assertEquals(widths.getValue(10), widths.getValue(99), "$widths")
        assertTrue(widths.getValue(99) < widths.getValue(100), "$widths")
    }

    @Test
    fun `with no likes the card's pill is the heart alone, round, at the target's end`() = assertRoundAtEnd(SeeroLikeButton.Size.Card)

    @Test
    fun `with no likes the hero's pill is the heart alone, round, at the target's end`() = assertRoundAtEnd(SeeroLikeButton.Size.Hero)

    private fun assertRoundAtEnd(size: SeeroLikeButton.Size) {
        compose.mainClock.autoAdvance = true
        show(0, size = size)
        val pill = pill()
        assertEquals(pill.height, pill.width, "a circle")
        val target = compose.onNodeWithTag(LIKE_BUTTON_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue(target.width > pill.width, "narrower than its 48dp target")
        assertEquals(target.right, pill.boundsInRoot.right, "drawn at the target's end")
    }

    @Test
    fun `the pill itself grows with the roll, its end edge still`() {
        show(9)
        val before = pill()
        count = 10
        midRoll()
        val during = pill()
        settle()
        val after = pill()
        assertTrue(
            during.width in (before.width + 1) until after.width,
            "9 → 10 animates: ${before.width}, ${during.width}, ${after.width}",
        )
        assertEquals(before.boundsInRoot.right, during.boundsInRoot.right, "it grows inward, from its end")
        assertEquals(before.boundsInRoot.right, after.boundsInRoot.right)
    }

    /** In Arabic the end is the left: the round pill sits at the target's left and grows to the right from there. */
    @Test
    fun `in Arabic the pill is anchored at its left end, round and growing`() {
        show(0, language = AppLanguage.ARABIC)
        val round = pill()
        val target = compose.onNodeWithTag(LIKE_BUTTON_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(target.left, round.boundsInRoot.left, "drawn at the target's end, its left")
        count = 9
        settle()
        val nine = pill()
        count = 10
        midRoll()
        val during = pill()
        assertTrue(during.width > nine.width, "growing: ${nine.width}, ${during.width}")
        assertEquals(nine.boundsInRoot.left, during.boundsInRoot.left, "its left end stays put")
        assertTrue(during.boundsInRoot.right > nine.boundsInRoot.right, "it grows toward the start, the right")
    }

    @Test
    fun `the first like grows the circle into a pill, gradually`() {
        show(0)
        val round = pill().width
        count = 1
        liked = true
        midRoll()
        val during = pill().width
        settle()
        assertTrue(during in (round + 1) until pill().width, "0 → 1 animates: $round, $during, ${pill().width}")
    }

    @Test
    fun `under reduce motion the pill takes its new width at once`() {
        show(9, reducedMotion = true)
        val before = pill().width
        count = 10
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        val now = pill().width
        settle()
        assertTrue(now > before, "already wider: $before, $now")
        assertEquals(pill().width, now, "no animation under reduce motion")
    }

    @Test
    fun `the widest width a neighbour lays out against is the pill's at two digits`() {
        compose.mainClock.autoAdvance = true
        var widest = 0
        show(10, alongside = { widest = with(LocalDensity.current) { seeroLikeButtonWidestWidth().roundToPx() } })
        assertEquals(widest, targetWidth(), "at 10")
        count = 99
        compose.waitForIdle()
        assertEquals(widest, targetWidth(), "at 99")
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
        show(12, size = SeeroLikeButton.Size.Hero)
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
        assertEquals(with(compose.density) { SeeroSize.touchTarget.roundToPx() }, target, "the target's height")
    }

    private fun show(
        count: Int,
        liked: Boolean = false,
        reducedMotion: Boolean = false,
        size: SeeroLikeButton.Size = SeeroLikeButton.Size.Card,
        alongside: @Composable () -> Unit = {},
        language: AppLanguage = AppLanguage.ENGLISH,
    ) {
        this.count = count
        this.liked = liked
        compose.setContent {
            ProvideAppLanguage(language) {
                val locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English
                SeeroTheme(locale = locale, reducedMotion = reducedMotion) {
                    // At the end of the row, as both callers anchor it, so it grows toward the start.
                    Box(Modifier.fillMaxWidth().padding(CANVAS_PADDING), contentAlignment = Alignment.TopEnd) {
                        alongside()
                        // A photo under the pill that opens on a tap, as the trip page's do.
                        Box(Modifier.matchParentSize().clickable { photoTaps++ })
                        SeeroLikeButton(
                            props =
                                SeeroLikeButton.Props(
                                    liked = this@SeeroLikeButtonTest.liked,
                                    count = this@SeeroLikeButtonTest.count,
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
        compose.mainClock.advanceTimeBy(SeeroMotion.Medium.toLong() + ANIMATION_SETTLE_MARGIN_MILLIS)
        compose.waitForIdle()
    }

    private fun targetWidth(): Int =
        compose
            .onNodeWithTag(LIKE_BUTTON_TAG)
            .fetchSemanticsNode()
            .size.width

    /** The drawn pill (not its touch target). */
    private fun pill() =
        compose.onNodeWithTag(LIKE_PILL_TAG, useUnmergedTree = true).fetchSemanticsNode().let {
            Pill(it.size.width, it.size.height, it.boundsInRoot)
        }

    private data class Pill(
        val width: Int,
        val height: Int,
        val boundsInRoot: Rect,
    )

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

/** The same at the common fractional densities (MP-M6 review): 420dpi (2.625), 440dpi (2.75), 560dpi (3.5). */
@Config(qualifiers = "en-w360dp-h640dp-420dpi")
class SeeroLikeButtonTest420dpi : SeeroLikeButtonTest()

@Config(qualifiers = "en-w360dp-h640dp-440dpi")
class SeeroLikeButtonTest440dpi : SeeroLikeButtonTest()

@Config(qualifiers = "en-w360dp-h640dp-560dpi")
class SeeroLikeButtonTest560dpi : SeeroLikeButtonTest()
