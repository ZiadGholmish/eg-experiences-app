package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.hostworkspace.data.FakeHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.NASR_CITY_PICKUP
import eg.seero.feature.hostworkspace.data.TAHRIR_PICKUP
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleDepartureWithPickups
import eg.seero.feature.hostworkspace.presentation.components.pickupGroups
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Host mode's pickup points (MK-M1): the manifest grouped by pickup, the broadcast to one, the manual booking's pick. */
class HostPickupTest {
    private companion object {
        val START: Instant = Instant.parse("2026-11-20T16:00:00Z")
    }

    private fun TestScope.viewModel(repository: FakeHostWorkspaceRepository): HostDepartureViewModel {
        var keys = 0
        // The device clock on the test's virtual time, so a broadcast lock's wait never outlives the test.
        val clock =
            object : Clock {
                override fun now(): Instant = START + testScheduler.currentTime.milliseconds
            }
        return HostDepartureViewModel("dep", repository, clock, newKey = { "key-${++keys}" }).also { runCurrent() }
    }

    private fun withPickups() = FakeHostWorkspaceRepository(departure = { AppResult.Success(sampleDepartureWithPickups()) })

    @Test
    fun `the manifest groups by pickup in route order - a booking naming none boards at the first`() {
        val groups = sampleDepartureWithPickups().pickupGroups()!!

        assertEquals(listOf(TAHRIR_PICKUP.id, NASR_CITY_PICKUP.id), groups.map { it.pickup.pickup.id })
        assertEquals(listOf("SEERO-7K2M9QXA", "SEERO-5Q7E3UFG"), groups[0].travellers.map { it.ref })
        assertEquals(listOf("SEERO-3H8N2RTB", "SEERO-9P4W6YCD"), groups[1].travellers.map { it.ref })
    }

    @Test
    fun `a date with at most one pickup is not grouped`() {
        assertNull(sampleDeparture().pickupGroups())
    }

    @Test
    fun `a broadcast goes to the pickup picked - or to everyone`() =
        runViewModelTest {
            val repository = withPickups()
            val vm = viewModel(repository)

            vm.openBroadcast()
            vm.onBroadcastPickup(NASR_CITY_PICKUP.id)
            vm.onBroadcastMessage("الأتوبيس هيتأخر ربع ساعة")
            vm.reviewBroadcast()
            vm.sendBroadcast()
            runCurrent()

            assertEquals(listOf<String?>(NASR_CITY_PICKUP.id), repository.broadcastPickups)
        }

    @Test
    fun `a pickup taken off meanwhile sends the broadcast back to writing - to everyone`() =
        runViewModelTest {
            val gone = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, reason = ApiErrorReasons.PICKUP_UNKNOWN)
            val repository = withPickups().apply { broadcast = { _, _ -> AppResult.Failure(gone) } }
            val vm = viewModel(repository)

            vm.openBroadcast()
            vm.onBroadcastPickup(NASR_CITY_PICKUP.id)
            vm.onBroadcastMessage("رسالة")
            vm.reviewBroadcast()
            vm.sendBroadcast()
            runCurrent()

            val form = vm.uiState.value.broadcast!!
            assertEquals(BroadcastProblem.PickupGone, form.problem)
            assertEquals(BroadcastStep.Compose, form.step)
            assertNull(form.pickupId)
        }

    @Test
    fun `among several pickups a manual booking needs one - and sends it`() =
        runViewModelTest {
            val repository = withPickups()
            val vm = viewModel(repository)

            vm.openManualBooking("ar")
            vm.onManualName("كريم السيد")
            vm.onManualPhone("01044127739")
            vm.reviewManual()
            assertTrue(
                vm.uiState.value.manual!!
                    .pickupMissing,
            )
            assertEquals(
                ManualStep.Edit,
                vm.uiState.value.manual!!
                    .step,
            )

            vm.onManualPickup(NASR_CITY_PICKUP.id)
            vm.reviewManual()
            vm.addManualBooking()
            runCurrent()

            assertEquals(
                NASR_CITY_PICKUP.id,
                repository.manualBookings
                    .single()
                    .second.pickupId,
            )
        }

    @Test
    fun `a date with one pickup asks for none`() =
        runViewModelTest {
            val vm = viewModel(FakeHostWorkspaceRepository())
            vm.openManualBooking("ar")
            assertFalse(
                vm.uiState.value.manual!!
                    .pickupRequired,
            )
        }

    @Test
    fun `a pickup taken off the trip is no choice - one live pickup asks for none`() =
        runViewModelTest {
            val departure =
                sampleDepartureWithPickups().let { d ->
                    d.copy(
                        pickups =
                            d.pickups.map {
                                if (it.pickup.id ==
                                    NASR_CITY_PICKUP.id
                                ) {
                                    it.copy(pickup = it.pickup.copy(removed = true))
                                } else {
                                    it
                                }
                            },
                    )
                }
            val vm = viewModel(FakeHostWorkspaceRepository(departure = { AppResult.Success(departure) }))
            vm.openManualBooking("ar")
            assertFalse(
                vm.uiState.value.manual!!
                    .pickupRequired,
            )
            // The manifest still groups the bookings that name it.
            assertEquals(2, departure.pickupGroups()!!.size)
        }

    @Test
    fun `a pickup taken off while the form is open - one left - the booking can still be added`() =
        runViewModelTest {
            // Review #1: staff take Nasr City off between the read and the Add; the re-read manifest has one live pickup.
            val gone = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, reason = ApiErrorReasons.PICKUP_UNKNOWN)
            val oneLeft =
                sampleDepartureWithPickups().let { d ->
                    d.copy(
                        pickups =
                            d.pickups.map {
                                if (it.pickup.id ==
                                    NASR_CITY_PICKUP.id
                                ) {
                                    it.copy(pickup = it.pickup.copy(removed = true))
                                } else {
                                    it
                                }
                            },
                    )
                }
            var refuse = true
            val repository =
                withPickups().apply {
                    createManualBooking = { _, _, _ ->
                        if (refuse) {
                            refuse = false
                            departure = { AppResult.Success(oneLeft) }
                            AppResult.Failure(gone)
                        } else {
                            AppResult.Success(oneLeft)
                        }
                    }
                }
            val vm = viewModel(repository)

            vm.openManualBooking("ar")
            vm.onManualName("كريم السيد")
            vm.onManualPhone("01044127739")
            vm.onManualPickup(NASR_CITY_PICKUP.id)
            vm.reviewManual()
            vm.addManualBooking()
            runCurrent()

            val form = vm.uiState.value.manual!!
            assertFalse(form.pickupRequired, "one live pickup left: the server takes it, nothing to pick")
            assertTrue(form.valid)
            vm.reviewManual()
            assertEquals(
                ManualStep.Review,
                vm.uiState.value.manual!!
                    .step,
            )
            vm.addManualBooking()
            runCurrent()

            assertEquals(listOf(NASR_CITY_PICKUP.id, null), repository.manualBookings.map { it.second.pickupId })
            assertNull(vm.uiState.value.manual)
        }

    @Test
    fun `a refused pickup on a manual booking goes back to the fields - pick again`() =
        runViewModelTest {
            val required = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, reason = ApiErrorReasons.PICKUP_REQUIRED)
            val repository = withPickups().apply { createManualBooking = { _, _, _ -> AppResult.Failure(required) } }
            val vm = viewModel(repository)

            vm.openManualBooking("ar")
            vm.onManualName("كريم السيد")
            vm.onManualPhone("01044127739")
            vm.onManualPickup(NASR_CITY_PICKUP.id)
            vm.reviewManual()
            vm.addManualBooking()
            runCurrent()

            val form = vm.uiState.value.manual!!
            assertEquals(ManualProblem.PickupGone, form.problem)
            assertEquals(ManualStep.Edit, form.step)
            assertNull(form.pickupId)
        }
}
