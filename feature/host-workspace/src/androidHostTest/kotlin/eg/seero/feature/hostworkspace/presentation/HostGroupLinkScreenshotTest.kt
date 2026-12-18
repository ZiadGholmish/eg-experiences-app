package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToKey
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleGroupLink
import eg.seero.feature.hostworkspace.data.sampleTravellers
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.presentation.components.GroupLinkCard
import eg.seero.feature.hostworkspace.presentation.components.GroupLinkCardActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * MW2-M1, the WhatsApp group of a host's date × {ar, en} (× dark for the manifest): the manifest with a saved link, the
 * send's counts as its notice, and scrolled to a traveller's "queued" mark; the card with no link, after a send with no answer ("Try
 * again"), and on a called-off date (Remove only); the paste sheet replacing a link with a malformed one; the remove
 * confirm. Drawn from the stateless content, the sheets without their window.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HostGroupLinkScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val queued =
        sampleTravellers().mapIndexed { index, traveller ->
            if (index == 0) traveller.copy(groupLinkSentAt = "2026-11-19T20:16:00+02:00") else traveller
        }
    private val withLink = sampleDeparture(bookings = queued, groupLink = sampleGroupLink(sentCount = 1))
    private val manifest =
        HostDepartureUiState(
            load = ManifestLoad.Loaded(withLink),
            notice = ManifestNotice.GroupLinkSent(sentTo = 2, alreadySent = 1, unreachable = 1),
        )

    @Test fun manifestAr() = shoot("host_group_manifest", AppLanguage.ARABIC) { HostDepartureContent(manifest, HostDepartureActions()) }

    @Test fun manifestEn() = shoot("host_group_manifest", AppLanguage.ENGLISH) { HostDepartureContent(manifest, HostDepartureActions()) }

    @Test fun manifestDarkAr() =
        shoot("host_group_manifest_dark", AppLanguage.ARABIC, dark = true) { HostDepartureContent(manifest, HostDepartureActions()) }

    @Test fun manifestDarkEn() =
        shoot("host_group_manifest_dark", AppLanguage.ENGLISH, dark = true) { HostDepartureContent(manifest, HostDepartureActions()) }

    /** Scrolled to who is on the bus: the first traveller's "Group link queued" mark. */
    @Test fun queuedAr() =
        shoot("host_group_queued", AppLanguage.ARABIC, before = ::toList) {
            HostDepartureContent(manifest, HostDepartureActions())
        }

    @Test fun queuedEn() =
        shoot("host_group_queued", AppLanguage.ENGLISH, before = ::toList) {
            HostDepartureContent(manifest, HostDepartureActions())
        }

    private fun toList() {
        compose.onNode(hasScrollToKeyAction()).performScrollToKey(LIST_HEADER_KEY)
    }

    @Test fun noneAr() = card("host_group_none", AppLanguage.ARABIC, sampleDeparture(), GroupLinkUi())

    @Test fun noneEn() = card("host_group_none", AppLanguage.ENGLISH, sampleDeparture(), GroupLinkUi())

    private val noAnswer = GroupLinkUi(sendProblem = GroupLinkProblem.NoAnswer)

    @Test fun noAnswerAr() = card("host_group_no_answer", AppLanguage.ARABIC, withLink, noAnswer)

    @Test fun noAnswerEn() = card("host_group_no_answer", AppLanguage.ENGLISH, withLink, noAnswer)

    /** Everyone with a phone has the link; one guest with no phone has not, so no "every booking" line. */
    private val noPhone =
        sampleDeparture(
            bookings =
                sampleTravellers().mapIndexed { index, traveller ->
                    if (index == 0) traveller.copy(phone = null) else traveller.copy(groupLinkSentAt = "2026-11-19T20:16:00+02:00")
                },
            groupLink = sampleGroupLink(sentCount = sampleTravellers().size - 1),
        )

    @Test fun noPhoneAr() = card("host_group_no_phone", AppLanguage.ARABIC, noPhone, GroupLinkUi())

    @Test fun noPhoneEn() = card("host_group_no_phone", AppLanguage.ENGLISH, noPhone, GroupLinkUi())

    private val closed = sampleDeparture(status = HostDepartureStatus.CANCELLED, bookings = queued, groupLink = sampleGroupLink())

    @Test fun closedAr() = card("host_group_closed", AppLanguage.ARABIC, closed, GroupLinkUi())

    @Test fun closedEn() = card("host_group_closed", AppLanguage.ENGLISH, closed, GroupLinkUi())

    private val invalid =
        GroupLinkEditor(input = "https://wa.me/201066312210", replacing = true, checked = true, problem = GroupLinkProblem.Invalid)

    @Test fun editorInvalidAr() =
        shoot("host_group_editor_invalid", AppLanguage.ARABIC) { GroupLinkEditorSheet(invalid, GroupLinkEditorActions(), inSheet = false) }

    @Test fun editorInvalidEn() =
        shoot("host_group_editor_invalid", AppLanguage.ENGLISH) { GroupLinkEditorSheet(invalid, GroupLinkEditorActions(), inSheet = false) }

    private val tooSoon = GroupLinkRemoval(problem = GroupLinkProblem.TooSoon(Instant.parse("2026-11-19T21:00:00+02:00")))

    @Test fun removeAr() =
        shoot(
            "host_group_remove",
            AppLanguage.ARABIC,
        ) { GroupLinkRemovalSheet(GroupLinkRemoval(), GroupLinkRemovalActions(), inSheet = false) }

    @Test fun removeTooSoonEn() =
        shoot(
            "host_group_remove_too_soon",
            AppLanguage.ENGLISH,
        ) { GroupLinkRemovalSheet(tooSoon, GroupLinkRemovalActions(), inSheet = false) }

    @Test fun removeEn() =
        shoot(
            "host_group_remove",
            AppLanguage.ENGLISH,
        ) { GroupLinkRemovalSheet(GroupLinkRemoval(), GroupLinkRemovalActions(), inSheet = false) }

    @Test fun removeTooSoonAr() =
        shoot(
            "host_group_remove_too_soon",
            AppLanguage.ARABIC,
        ) { GroupLinkRemovalSheet(tooSoon, GroupLinkRemovalActions(), inSheet = false) }

    private fun card(
        prefix: String,
        language: AppLanguage,
        departure: HostDepartureDto,
        ui: GroupLinkUi,
    ) = shoot(prefix, language) {
        Column(Modifier.padding(SeeroSpacing.gutter)) { GroupLinkCard(departure, ui, GroupLinkCardActions()) }
    }

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
        before: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = if (dark) SeeroThemeName.Dark else SeeroThemeName.LakeBurullus,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        before()
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        /** The manifest's list header item (HostDepartureScreen's `KEY_LIST_HEADER`). */
        const val LIST_HEADER_KEY = "list_header"
    }
}
