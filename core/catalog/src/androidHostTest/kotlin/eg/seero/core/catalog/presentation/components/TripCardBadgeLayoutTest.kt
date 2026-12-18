package eg.seero.core.catalog.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import eg.seero.core.catalog.data.LikeState
import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.LIKE_BUTTON_TAG
import eg.seero.core.designsystem.components.seeroLikeButtonWidestWidth
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.ANIMATION_SETTLE_MARGIN_MILLIS
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MP-M6: the like pill hugs its count and grows with a like, but the badges beside it on a narrow Arabic grid card do
 * not move: a badge that fits beside the round heart at 0 stays beside the pill at 1 and at 10, at rest and mid-roll.
 */
@RunWith(RobolectricTestRunner::class)
// Native graphics: the badges' and the digits' widths are measured with real fonts.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// As wide as a Home card grid's card (MH-M1, two to a row on a 360dp phone): the screen is the card.
@Config(qualifiers = "ar-w158dp-h800dp-xhdpi")
open class TripCardBadgeLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    private var count by mutableIntStateOf(0)

    @Test
    fun theBadgesKeepTheirPlacesFromNoLikesTo99() {
        show()
        val places =
            listOf(0, 1, 9, 10, 99).associateWith { n ->
                count = n
                compose.waitForIdle()
                badges()
            }
        assertEquals(1, places.values.distinct().size, "badge bounds by count: $places")
    }

    @Test
    fun theBadgesHoldStillWhileThePillGrows() {
        // 0 → 1: the round heart grows into a pill, the case that would push this badge under it.
        show()
        val before = badges()
        compose.mainClock.autoAdvance = false
        count = 1
        repeat(MID_ROLL_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            assertEquals(before, badges(), "frame $it of the roll")
        }
        compose.mainClock.advanceTimeBy(SeeroMotion.Medium.toLong() + ANIMATION_SETTLE_MARGIN_MILLIS)
        compose.waitForIdle()
        assertEquals(before, badges())
    }

    /**
     * At two digits the badges' reserve is the heart's live box to the pixel, padding included (rounded per side, as
     * `Modifier.padding` lays it out): at 420dpi adding the padding in dp first came out a pixel short (review #1).
     */
    @Test
    fun theReserveIsTheHeartsLiveBoxAtTwoDigits() {
        var widest: Dp? = null
        show { widest = seeroLikeButtonWidestWidth() }
        listOf(10, 99).forEach { n ->
            count = n
            compose.waitForIdle()
            val target =
                compose
                    .onNodeWithTag(LIKE_BUTTON_TAG)
                    .fetchSemanticsNode()
                    .size.width
            with(compose.density) {
                val liveBox = target + 2 * HeartPadding.roundToPx()
                assertEquals(liveBox, heartRoom(0, widest), "at $n: the reserve")
                assertEquals(liveBox, heartRoom(liveBox, widest), "at $n")
            }
        }
    }

    private fun show(alongside: @Composable () -> Unit = {}) {
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ARABIC) {
                SeeroTheme(locale = SeeroLocale.Arabic) {
                    alongside()
                    TripCard(CARD, "للفرد", onClick = {}, compact = true, like = LikeState(liked = count > 0, count = count))
                }
            }
        }
        compose.waitForIdle()
    }

    private fun badges(): List<Rect> =
        listOf(BADGE, NIGHTS).map { compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }

    private companion object {
        const val BADGE = "موسم الفلامنجو"
        const val NIGHTS = "ليلتين"
        const val MID_ROLL_FRAMES = 6
        val CARD =
            TripCardDto(
                slug = "flamingo-season",
                title = "الفجر على بحيرة البرلس",
                durationLabel = "يومين · ليلة",
                nights = 2,
                price = MoneyDto(amount = 450, currencyCode = "EGP"),
                badge = BadgeDto(label = BADGE, tone = "primary"),
            )
    }
}

/** The same at the common fractional densities, where padding and insets round per side (MP-M6 review #1). */
@Config(qualifiers = "ar-w158dp-h800dp-420dpi")
class TripCardBadgeLayoutTest420dpi : TripCardBadgeLayoutTest()

@Config(qualifiers = "ar-w158dp-h800dp-440dpi")
class TripCardBadgeLayoutTest440dpi : TripCardBadgeLayoutTest()

@Config(qualifiers = "ar-w158dp-h800dp-560dpi")
class TripCardBadgeLayoutTest560dpi : TripCardBadgeLayoutTest()
