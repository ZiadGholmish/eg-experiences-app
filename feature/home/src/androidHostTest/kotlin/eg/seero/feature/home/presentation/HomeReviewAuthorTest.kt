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
 * MP-M2/MP-M3: Home's review card is itself a link to its trip; every reviewer's name is a link of its own, to the
 * public profile (`authorPublicId`) or, with no id, to the "This account is private" page (null). A tap on the name
 * opens the profile page and not the trip; a tap elsewhere still opens the trip. Goldens × {ar, en}: a public and a
 * private author, drawn the same.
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
    fun `a private author's name opens the private page - with null - as a button with the same label`() {
        val actions = mutableListOf<HomeAction>()
        show(AppLanguage.ENGLISH) { actions += it }

        val links = compose.onAllNodesWithTag(REVIEW_AUTHOR_LINK_TAG, useUnmergedTree = true)
        links.assertCountEquals(2)
        links[1].performClick()
        assertEquals(listOf<HomeAction>(HomeAction.OpenTraveller(null)), actions)
        listOf(0 to "Mona S.", 1 to "A traveller").forEach { (index, name) ->
            val node = links[index].fetchSemanticsNode()
            assertEquals("Open $name’s profile", node.config.getOrNull(SemanticsActions.OnClick)?.label)
            assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        }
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
