package eg.seero.core.designsystem.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.nav_item_unread
import eg.seero.core.localization.generated.resources.nav_item_upcoming
import org.jetbrains.compose.resources.StringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals

/**
 * The Alerts badge for screen readers (M3-M0b, handoff §1): the pill is hidden, and the item says the
 * count once inside its label, "Alerts, 3 unread", with 9+ read as "more than 9". A tab without a count
 * says its name only. My trips says its count in its own words, "My trips, 2 upcoming" (MV-M15).
 */
@RunWith(RobolectricTestRunner::class)
class SeeroNavigationBarSemanticsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun bar(
        count: Int?,
        language: AppLanguage = AppLanguage.ENGLISH,
        onSelect: (Int) -> Unit = {},
        label: String = ALERTS,
        spoken: StringResource = Res.string.nav_item_unread,
    ) = compose.setContent {
        ProvideAppLanguage(language) {
            SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                SeeroNavigationBar(
                    props =
                        SeeroNavigationBar.Props(
                            items =
                                listOf(
                                    SeeroNavigationBar.Item(HOME, SeeroIcons.Home, selected = true, testTag = "home"),
                                    SeeroNavigationBar.Item(
                                        label,
                                        SeeroIcons.Notifications,
                                        selected = false,
                                        testTag = "alerts",
                                        badgeCount = count,
                                        badgeSpoken = spoken,
                                    ),
                                ),
                            onSelect = onSelect,
                        ),
                )
            }
        }
    }

    @Test
    fun `a count is said in the item's label and the pill is silent`() {
        bar(count = 3)

        compose.onNodeWithContentDescription("Alerts, 3 unread").assertExists()
        // Neither the pill's "3" nor a second "Alerts" reaches the merged tree: the item is read once.
        compose.onAllNodesWithText("3").assertCountEquals(0)
        compose.onAllNodesWithText(ALERTS).assertCountEquals(0)
    }

    @Test
    fun `more than nine shows 9+ and is read as more than 9`() {
        bar(count = 12)

        compose.onNodeWithContentDescription("Alerts, more than 9 unread").assertExists()
        compose.onAllNodesWithText("9+").assertCountEquals(0)
    }

    @Test
    fun `no count, or zero, is no badge and just the name`() {
        bar(count = 0)

        compose.onNodeWithContentDescription(ALERTS).assertExists()
        assertEquals(null, SeeroNavigationBar.badgeText(0))
        assertEquals(null, SeeroNavigationBar.badgeText(null))
        assertEquals("1", SeeroNavigationBar.badgeText(1))
        assertEquals("9", SeeroNavigationBar.badgeText(9))
        assertEquals("9+", SeeroNavigationBar.badgeText(10))
    }

    @Test
    fun `in Arabic the count is said in Arabic`() {
        bar(count = 12, language = AppLanguage.ARABIC)

        compose.onNodeWithContentDescription("$ALERTS، أكتر من 9 جديدة").assertExists()
    }

    @Test
    fun `My trips says its trips ahead - MV-M15`() {
        bar(count = 2, label = MY_TRIPS, spoken = Res.string.nav_item_upcoming)

        compose.onNodeWithContentDescription("My trips, 2 upcoming").assertExists()
        compose.onAllNodesWithText("2").assertCountEquals(0)
    }

    @Test
    fun `My trips in Arabic - and more than nine - MV-M15`() {
        bar(count = 10, label = MY_TRIPS_AR, spoken = Res.string.nav_item_upcoming, language = AppLanguage.ARABIC)

        compose.onNodeWithContentDescription("$MY_TRIPS_AR، أكتر من 9 جاية").assertExists()
    }

    @Test
    fun `a tap on the badged item still selects it`() {
        var tapped: Int? = null
        bar(count = 3, onSelect = { tapped = it })

        compose.onNodeWithTag("alerts").performClick()

        assertEquals(1, tapped)
    }

    private companion object {
        const val HOME = "Home"
        const val ALERTS = "Alerts"
        const val MY_TRIPS = "My trips"
        const val MY_TRIPS_AR = "رحلاتي"
    }
}
