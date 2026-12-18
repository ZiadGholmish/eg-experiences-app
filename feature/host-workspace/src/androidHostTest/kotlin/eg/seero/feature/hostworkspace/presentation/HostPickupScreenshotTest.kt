package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.hostworkspace.data.NASR_CITY_PICKUP
import eg.seero.feature.hostworkspace.data.TAHRIR_PICKUP
import eg.seero.feature.hostworkspace.data.sampleDepartureWithPickups
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * MK-M1, host mode × {ar, en}: the manifest grouped by pickup point (each stop's time and counts over its bookings), the
 * broadcast sent to one pickup (written, then confirmed naming the stop), and the manual booking asking where the guest
 * boards (the edge: Review pressed with none picked). The second pickup reads past midnight in the confirm shot.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class HostPickupScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun departure(language: AppLanguage): HostDepartureDto {
        val departure = sampleDepartureWithPickups()
        if (language == AppLanguage.ARABIC) return departure
        return departure.copy(
            dayLabel = "Sat 21 Nov",
            pickups =
                departure.pickups.map {
                    when (it.pickup.id) {
                        TAHRIR_PICKUP.id -> it.copy(pickup = it.pickup.copy(placeName = "Tahrir Square", city = "Cairo"))
                        NASR_CITY_PICKUP.id -> it.copy(pickup = it.pickup.copy(placeName = "City Stars", city = "Nasr City"))
                        else -> it
                    }
                },
        )
    }

    private fun pickups(departure: HostDepartureDto) = SheetPickups(departure.pickups, LocalDate.parse(departure.date))

    @Test fun manifestAr() = shootManifest(AppLanguage.ARABIC)

    @Test fun manifestEn() = shootManifest(AppLanguage.ENGLISH)

    private fun shootManifest(language: AppLanguage) =
        shoot("host_manifest_pickups", language) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.Loaded(departure(language))), HostDepartureActions())
        }

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun broadcastAr() = shootBroadcast(AppLanguage.ARABIC, confirm = false)

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun broadcastEn() = shootBroadcast(AppLanguage.ENGLISH, confirm = false)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun broadcastConfirmAr() = shootBroadcast(AppLanguage.ARABIC, confirm = true)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun broadcastConfirmEn() = shootBroadcast(AppLanguage.ENGLISH, confirm = true)

    private fun shootBroadcast(
        language: AppLanguage,
        confirm: Boolean,
    ) {
        val arabic = language == AppLanguage.ARABIC
        // The confirm shot's stop is past midnight (a 23:45 bus): its time carries the next day's date.
        val departure =
            departure(language).let { d ->
                if (!confirm) {
                    d
                } else {
                    d.copy(
                        pickups =
                            d.pickups.map {
                                if (it.pickup.id ==
                                    NASR_CITY_PICKUP.id
                                ) {
                                    it.copy(pickup = it.pickup.copy(timeLocal = "00:15", dayOffset = 1))
                                } else {
                                    it
                                }
                            },
                    )
                }
            }
        val form =
            BroadcastForm(
                message = if (arabic) MESSAGE_AR else MESSAGE_EN,
                pickupId = NASR_CITY_PICKUP.id,
                step = if (confirm) BroadcastStep.Confirm else BroadcastStep.Compose,
            )
        shoot(if (confirm) "host_broadcast_pickup_confirm" else "host_broadcast_pickup", language) {
            BroadcastSheet(
                form,
                departure.dayLabel,
                departure.bookings.size,
                BroadcastActions(),
                inSheet = false,
                pickups = pickups(departure),
            )
        }
    }

    @Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
    @Test
    fun manualMissingAr() = shootManual(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
    @Test
    fun manualMissingEn() = shootManual(AppLanguage.ENGLISH)

    private fun shootManual(language: AppLanguage) {
        val arabic = language == AppLanguage.ARABIC
        val departure = departure(language)
        val form =
            ManualForm(
                name = if (arabic) "كريم السيد" else "Karim El Sayed",
                phone = "01044127739",
                partySize = 3,
                locale = language.tag,
                pickupRequired = true,
                checked = true,
            )
        shoot("host_manual_pickup_missing", language) {
            ManualBookingSheet(form, departure.dayLabel, ManualActions(), inSheet = false, pickups = pickups(departure))
        }
    }

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = SeeroThemeName.LakeBurullus,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        const val MESSAGE_AR = "اللي راكبين من سيتي ستارز: الأتوبيس هيتأخر ربع ساعة."
        const val MESSAGE_EN = "City Stars riders: the bus is 15 minutes late."
    }
}
