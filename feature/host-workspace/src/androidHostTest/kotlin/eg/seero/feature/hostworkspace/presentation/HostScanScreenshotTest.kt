package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToKey
import eg.seero.core.boarding.NotValidReason
import eg.seero.core.boarding.RefForm
import eg.seero.core.boarding.RefProblem
import eg.seero.core.boarding.ScanOutcome
import eg.seero.core.boarding.ScanPhase
import eg.seero.core.boarding.ScanProblem
import eg.seero.core.boarding.UndoProblem
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.platform.CameraAccess
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.hostworkspace.data.sampleBoardedBooking
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleTravellers
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * M5-M5, the ticket scanner × {ar, en}: looking (the camera is a plain ground here: Robolectric has none) and checking;
 * the results (green BOARDED, amber ALREADY_BOARDED with the time, red WRONG_DEPARTURE and NOT_VALID); no answer; undo
 * refused and undone; the camera not asked yet, refused and refused for good; typing a reference with an error; and the
 * manifest with who boarded and the boarded count. Drawn from the stateless content, the sheet without its window.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HostScanScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val at = Instant.parse("2026-11-21T05:12:40+02:00")
    private val boarded = HostScanUiState(phase = ScanPhase.Result(ScanOutcome.Boarded(sampleBoardedBooking(), at)))
    private val already =
        HostScanUiState(phase = ScanPhase.Result(ScanOutcome.AlreadyBoarded(sampleBoardedBooking(paid = false), at)))
    private val wrong = HostScanUiState(phase = ScanPhase.Result(ScanOutcome.WrongDeparture))
    private val revoked = HostScanUiState(phase = ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Revoked)))

    /** MR-M1: a code made before its booking moved to Sat 27 Dec. */
    private val moved =
        HostScanUiState(phase = ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Revoked, LocalDate(2026, 12, 27))))
    private val noAnswer = HostScanUiState(phase = ScanPhase.Failed(ScanProblem.NoAnswer))
    private val undoClosed =
        HostScanUiState(phase = ScanPhase.Result(ScanOutcome.Boarded(sampleBoardedBooking(), at), undoProblem = UndoProblem.Closed))
    private val undone = HostScanUiState(phase = ScanPhase.Undone("ندى حسن"))

    @Test fun lookingAr() = scanner("host_scan_looking", AppLanguage.ARABIC, HostScanUiState())

    @Test fun lookingEn() = scanner("host_scan_looking", AppLanguage.ENGLISH, HostScanUiState(torchOn = true))

    @Test fun checkingAr() = scanner("host_scan_checking", AppLanguage.ARABIC, HostScanUiState(phase = ScanPhase.Checking))

    @Test fun checkingEn() = scanner("host_scan_checking", AppLanguage.ENGLISH, HostScanUiState(phase = ScanPhase.Checking))

    @Test fun boardedAr() = scanner("host_scan_boarded", AppLanguage.ARABIC, boarded)

    @Test fun boardedEn() = scanner("host_scan_boarded", AppLanguage.ENGLISH, boarded)

    @Test fun boardedDarkAr() = scanner("host_scan_boarded_dark", AppLanguage.ARABIC, boarded, dark = true)

    @Test fun boardedDarkEn() = scanner("host_scan_boarded_dark", AppLanguage.ENGLISH, boarded, dark = true)

    @Test fun alreadyAr() = scanner("host_scan_already", AppLanguage.ARABIC, already)

    @Test fun alreadyEn() = scanner("host_scan_already", AppLanguage.ENGLISH, already)

    @Test fun wrongAr() = scanner("host_scan_wrong", AppLanguage.ARABIC, wrong)

    @Test fun wrongEn() = scanner("host_scan_wrong", AppLanguage.ENGLISH, wrong)

    @Test fun notValidAr() = scanner("host_scan_not_valid", AppLanguage.ARABIC, revoked)

    @Test fun notValidEn() = scanner("host_scan_not_valid", AppLanguage.ENGLISH, revoked)

    @Test fun movedAr() = scanner("host_scan_moved", AppLanguage.ARABIC, moved)

    @Test fun movedEn() = scanner("host_scan_moved", AppLanguage.ENGLISH, moved)

    @Test fun noAnswerAr() = scanner("host_scan_no_answer", AppLanguage.ARABIC, noAnswer)

    @Test fun noAnswerEn() = scanner("host_scan_no_answer", AppLanguage.ENGLISH, noAnswer)

    @Test fun undoClosedAr() = scanner("host_scan_undo_closed", AppLanguage.ARABIC, undoClosed)

    @Test fun undoClosedEn() = scanner("host_scan_undo_closed", AppLanguage.ENGLISH, undoClosed)

    @Test fun undoneAr() = scanner("host_scan_undone", AppLanguage.ARABIC, undone)

    @Test fun undoneEn() = scanner("host_scan_undone", AppLanguage.ENGLISH, undone)

    @Test fun cameraNotAskedAr() = scanner("host_scan_camera_ask", AppLanguage.ARABIC, HostScanUiState(), CameraAccess.NotAsked)

    @Test fun cameraNotAskedEn() = scanner("host_scan_camera_ask", AppLanguage.ENGLISH, HostScanUiState(), CameraAccess.NotAsked)

    @Test fun cameraDeniedAr() = scanner("host_scan_camera_denied", AppLanguage.ARABIC, HostScanUiState(), CameraAccess.Denied)

    @Test fun cameraDeniedEn() = scanner("host_scan_camera_denied", AppLanguage.ENGLISH, HostScanUiState(), CameraAccess.Denied)

    @Test fun cameraBlockedAr() = scanner("host_scan_camera_blocked", AppLanguage.ARABIC, HostScanUiState(), CameraAccess.Blocked)

    @Test fun cameraBlockedEn() = scanner("host_scan_camera_blocked", AppLanguage.ENGLISH, HostScanUiState(), CameraAccess.Blocked)

    @Test
    fun cameraBlockedDarkAr() = scanner("host_scan_camera_blocked_dark", AppLanguage.ARABIC, wrong, CameraAccess.Blocked, dark = true)

    @Test
    fun cameraBlockedDarkEn() = scanner("host_scan_camera_blocked_dark", AppLanguage.ENGLISH, wrong, CameraAccess.Blocked, dark = true)

    @Test fun refAr() = shoot("host_scan_ref", AppLanguage.ARABIC) { RefSheet(RefForm(text = "BRL-7K4M"), RefActions(), inSheet = false) }

    @Test
    fun refEn() =
        shoot("host_scan_ref", AppLanguage.ENGLISH) {
            RefSheet(RefForm(text = "BRL-7K4M", problem = RefProblem.Rejected), RefActions(), inSheet = false)
        }

    // ---------- the manifest: who boarded, and how many ----------

    private val boardedManifest =
        HostDepartureUiState(
            load =
                ManifestLoad.Loaded(
                    sampleDeparture(
                        bookings =
                            sampleTravellers().mapIndexed { index, traveller ->
                                if (index % 2 == 0) traveller.copy(boardedAt = "2026-11-21T05:0$index:00+02:00") else traveller
                            },
                    ).copy(bookingsBoarded = 2, seatsBoarded = 4),
                ),
        )

    @Test
    fun manifestBoardedAr() = boardedManifest("host_manifest_boarded", AppLanguage.ARABIC)

    @Test
    fun manifestBoardedEn() = boardedManifest("host_manifest_boarded", AppLanguage.ENGLISH)

    @Test
    fun manifestBoardedDarkAr() = boardedManifest("host_manifest_boarded_dark", AppLanguage.ARABIC, dark = true)

    @Test
    fun manifestBoardedDarkEn() = boardedManifest("host_manifest_boarded_dark", AppLanguage.ENGLISH, dark = true)

    /**
     * Scrolled to who is on the bus (MW2-M1 put the WhatsApp group card above it), so the boarded count and the first
     * travellers' marks, this shot's subject, are in view.
     */
    private fun boardedManifest(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
    ) = shoot(prefix, language, dark, before = { compose.onNode(hasScrollToKeyAction()).performScrollToKey(LIST_HEADER_KEY) }) {
        HostDepartureContent(boardedManifest, HostDepartureActions())
    }

    private fun scanner(
        prefix: String,
        language: AppLanguage,
        state: HostScanUiState,
        access: CameraAccess = CameraAccess.Granted,
        dark: Boolean = false,
    ) = shoot(prefix, language, dark) {
        HostScanContent(
            state = state,
            access = access,
            torchAvailable = true,
            actions = HostScanActions(),
            camera = { modifier -> Box(modifier.background(SeeroTheme.colors.primaryDeep)) },
        )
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
