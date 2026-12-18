package eg.seero.core.catalog.presentation.media

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.ReviewDto
import eg.seero.core.catalog.presentation.components.REVIEW_PHOTO_TAG
import eg.seero.core.catalog.presentation.components.ReviewCard
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The viewer over a screen (MV-M3): a review's photo opens it on that photo, TalkBack can open it too ("View full
 * screen"), the page under it is out of reach of a screen reader meanwhile, and Back closes the viewer rather than
 * leaving the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class MediaViewerHostTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val review =
        ReviewDto(
            author = "Mahmoud A.",
            rating = 5,
            photos =
                List(
                    3,
                ) { ImageDto(url = "http://127.0.0.1:9/review-$it.png", width = 900, height = 560, alt = "Review photo ${it + 1}") },
        )

    /** What the host said through `onOpenChange`, in order. */
    private val opened = mutableListOf<Boolean>()

    private fun showReview() {
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    MediaViewerHost(onOpenChange = { opened += it }) { Column { ReviewCard(review) } }
                }
            }
        }
    }

    @Test
    fun `a review photo opens the viewer on that photo`() {
        showReview()

        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[1].performClick()
        compose.waitForIdle()

        compose
            .onNodeWithTag(
                MEDIA_VIEWER_COUNTER_TAG,
            ).assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("2 of 3")))
    }

    @Test
    fun `a review photo keeps its name and offers "View full screen" to a screen reader`() {
        showReview()

        val photo = compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[0]
        photo.assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Review photo 1")))
        val label = photo.fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals("View full screen", label)
    }

    @Test
    fun `while open, the page under it is hidden from a screen reader`() {
        showReview()

        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[0].performClick()
        compose.waitForIdle()

        assertEquals(1, compose.onAllNodesWithTag(MEDIA_VIEWER_TAG).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag(REVIEW_PHOTO_TAG).fetchSemanticsNodes().size)
    }

    @Test
    fun `Back closes the viewer, and the screen stays`() {
        showReview()
        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[0].performClick()
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithTag(MEDIA_VIEWER_TAG).fetchSemanticsNodes().size)
        assertTrue(compose.activity.onBackPressedDispatcher.hasEnabledCallbacks(), "the viewer takes Back")

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(0, compose.onAllNodesWithTag(MEDIA_VIEWER_TAG).fetchSemanticsNodes().size)
        assertEquals(3, compose.onAllNodesWithTag(REVIEW_PHOTO_TAG).fetchSemanticsNodes().size)
        assertTrue(!compose.activity.isFinishing, "Back did not leave the screen")
    }

    @Test
    fun `the close button closes it`() {
        showReview()
        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[2].performClick()
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithTag(MEDIA_VIEWER_TAG).fetchSemanticsNodes().size)

        compose.onNodeWithTag(MEDIA_VIEWER_CLOSE_TAG).performClick()
        compose.waitForIdle()

        assertEquals(0, compose.onAllNodesWithTag(MEDIA_VIEWER_TAG).fetchSemanticsNodes().size)
    }

    /** MV-M8: the app hides its bars for this host's tab from these, so open and closed are each said once, in order. */
    @Test
    fun `the host says when the viewer opens and once it has closed`() {
        showReview()
        assertEquals(emptyList(), opened, "nothing open yet")

        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[0].performClick()
        compose.waitForIdle()
        assertEquals(listOf(true), opened)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf(true, false), opened)
    }

    /**
     * M6-M5: the app is portrait-only, and the open viewer lets the phone turn sideways. The test activity declares no
     * orientation (unspecified), which is what closing must put back: the manifest's value, not a fixed one.
     */
    @Test
    fun `while open the phone may turn sideways - closing puts the declared orientation back`() {
        showReview()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)

        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[0].performClick()
        compose.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, compose.activity.requestedOrientation)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
    }

    @Test
    fun `the close button puts the declared orientation back too`() {
        showReview()
        compose.onAllNodesWithTag(REVIEW_PHOTO_TAG)[1].performClick()
        compose.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, compose.activity.requestedOrientation)

        compose.onNodeWithTag(MEDIA_VIEWER_CLOSE_TAG).performClick()
        compose.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
    }

    /** A process restored with the viewer's unlock still on the activity: the host locks it again on its first frame. */
    @Test
    fun `a stale unlock is undone when the host first draws`() {
        compose.runOnUiThread { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER }

        showReview()
        compose.waitForIdle()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
    }
}
