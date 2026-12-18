package eg.seero.feature.home.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eg.seero.core.catalog.presentation.WaitlistTags
import eg.seero.core.catalog.presentation.components.REVIEW_AUTHOR_LINK_TAG
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.home.model.HomeReviewDto
import eg.seero.feature.home.model.HomeTripRefDto
import eg.seero.feature.home.model.ReviewsSectionDto
import eg.seero.feature.home.navigation.HomeAction
import eg.seero.feature.home.presentation.components.HomeSection
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MP-M2: Home's review card is itself a link to its trip; a reviewer's name with an `authorPublicId` is a link of its
 * own, to the public profile (GAP-M2: with no id the name is plain text). A tap on the name opens the profile page and
 * not the trip; a tap elsewhere still opens the trip. Goldens × {ar, en}: a public author (a link) and a private one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HomeReviewAuthorTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the name opens the profile - the rest of the card the trip`() {
        val actions = mutableListOf<HomeAction>()
        show(AppLanguage.ENGLISH) { actions += it }

        compose.onAllNodesWithTag(REVIEW_AUTHOR_LINK_TAG, useUnmergedTree = true)[0].performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenTraveller(PUBLIC_ID)), actions)

        compose.onNodeWithText(LINKED_BODY).performClick()
        assertEquals(HomeAction.OpenTrip("burullus-dawn"), actions.last())
        assertEquals(2, actions.size)
    }

    @Test
    fun `only the public author's name is a link - a button with the profile label`() {
        show(AppLanguage.ENGLISH) {}

        val links = compose.onAllNodesWithTag(REVIEW_AUTHOR_LINK_TAG, useUnmergedTree = true)
        links.assertCountEquals(1)
        val node = links[0].fetchSemanticsNode()
        assertEquals("Open Mona S.’s profile", node.config.getOrNull(SemanticsActions.OnClick)?.label)
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
    }

    @Test
    fun `a tap on a private author's name opens the trip - not a profile`() {
        val actions = mutableListOf<HomeAction>()
        show(AppLanguage.ENGLISH) { actions += it }

        compose.onNodeWithText("A traveller").performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenTrip("white-desert")), actions)
    }

    @Test
    fun linkedArabic() = snap(AppLanguage.ARABIC)

    @Test
    fun linkedEnglish() = snap(AppLanguage.ENGLISH)

    private fun snap(language: AppLanguage) {
        show(language) {}
        compose.waitForIdle()
        compose.captureScreenshot("home_review_author_link_${language.tag}")
    }

    private fun show(
        language: AppLanguage,
        onAction: (HomeAction) -> Unit,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val section = parseHomeSections(listOf(reviews(arabic))) { error(it) }.single()
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Column(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(vertical = SeeroSpacing.lg),
                        ) {
                            HomeSection(
                                section,
                                perPersonLabel = if (arabic) "للفرد" else "per person",
                                waitlistTags = WaitlistTags.None,
                                onTripClick = {},
                                onAction = onAction,
                                likes = null,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun reviews(arabic: Boolean) =
        ReviewsSectionDto(
            id = "reviews",
            type = "reviews",
            title = if (arabic) "المسافرين بيقولوا" else "What travellers say",
            layout = "card_list",
            items =
                listOf(
                    HomeReviewDto(
                        "r1",
                        rating = 5,
                        author = if (arabic) "منى س." else "Mona S.",
                        authorPublicId = PUBLIC_ID,
                        tone = "secondary",
                        dateISO = LocalDate(2026, 10, 20),
                        verified = true,
                        body = if (arabic) "الفلامنجو وقت الشروق يستاهل الصحيان بدري." else LINKED_BODY,
                        trip = HomeTripRefDto("burullus-dawn", if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus"),
                    ),
                    HomeReviewDto(
                        "r2",
                        rating = 4,
                        author = if (arabic) "مسافر" else "A traveller",
                        tone = "quaternary",
                        dateISO = LocalDate(2026, 10, 12),
                        trip = HomeTripRefDto("white-desert", if (arabic) "الصحرا البيضا، ليلة" else "The White Desert, overnight"),
                    ),
                ),
        )

    private companion object {
        const val PUBLIC_ID = "3f9c2a7e5b1d4c8e9a0f6b2d7c4e1a95"
        const val LINKED_BODY = "The flamingos at sunrise were worth the early start."
    }
}
