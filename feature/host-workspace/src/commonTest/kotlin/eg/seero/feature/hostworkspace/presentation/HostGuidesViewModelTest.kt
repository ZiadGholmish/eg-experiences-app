package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.hostworkspace.data.FakeHostGuidesRepository
import eg.seero.feature.hostworkspace.data.FakeHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.GuideAsk
import eg.seero.feature.hostworkspace.data.GuideQuery
import eg.seero.feature.hostworkspace.data.apiError
import eg.seero.feature.hostworkspace.data.sampleAssignment
import eg.seero.feature.hostworkspace.data.sampleAssignments
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleGuide
import eg.seero.feature.hostworkspace.data.sampleOffers
import eg.seero.feature.hostworkspace.model.GuideAssignmentStatus
import eg.seero.feature.hostworkspace.model.GuideReportReason
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostGuideRatingDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * HG-M1: the guides of one of the host's dates. The list as the web orders it (holding the date first, a lapsed request
 * shown expired with no Remove, "Ask again" only on an own guide's latest no); asking an own guide by code (the code
 * sent) or from "Your guides", with a fee typed in pounds; asking a Seero guide at the rate shown, and PRICE_CHANGED
 * reading the list again; removal and its refusal once the trip started; rating and reporting after the date; every
 * refusal from its code and reason; the list read again after every change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HostGuidesViewModelTest {
    /** The sample date is Sat 21 Nov 2026, 05:00 Cairo. */
    private val beforeDate = Instant.parse("2026-11-20T10:00:00Z")
    private val afterDate = Instant.parse("2026-11-23T10:00:00Z")

    private fun TestScope.viewModel(
        guides: FakeHostGuidesRepository = FakeHostGuidesRepository(),
        workspace: FakeHostWorkspaceRepository = FakeHostWorkspaceRepository(),
        now: Instant = beforeDate,
    ): HostGuidesViewModel {
        val clock =
            object : Clock {
                override fun now(): Instant = now
            }
        return HostGuidesViewModel("d1", workspace, guides, clock).also { runCurrent() }
    }

    private fun HostGuidesViewModel.rows() = assertNotNull(uiState.value.loaded).rows

    // ---------- the list ----------

    @Test
    fun `the guides holding the date come first and each row offers what its status allows`() =
        runViewModelTest {
            val vm = viewModel()
            val rows = vm.rows()
            assertEquals(listOf("a1", "a3", "a2"), rows.map { it.assignment.id })
            val (accepted, pending, declined) = rows
            assertTrue(accepted.canRemove && pending.canRemove)
            assertFalse(declined.canRemove)
            assertTrue(declined.canAskAgain)
            // Before the date nothing is rated or reported.
            assertTrue(rows.none { it.canRate || it.reportReasons.isNotEmpty() })
        }

    @Test
    fun `a pending request past its expiry reads expired at once - with no remove - and an own one may be asked again`() =
        runViewModelTest {
            val lapsed = sampleAssignment(status = GuideAssignmentStatus.PENDING, expiresAt = "2026-11-20T09:00:00Z", respondedAt = null)
            val vm = viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(listOf(lapsed)) }))
            val row = vm.rows().single()
            assertEquals(GuideAssignmentStatus.EXPIRED, row.shownStatus)
            assertFalse(row.canRemove)
            assertTrue(row.canAskAgain)
        }

    @Test
    fun `a status this build does not know reads as ended`() =
        runViewModelTest {
            val vm =
                viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(listOf(sampleAssignment(status = "PAUSED"))) }))
            assertEquals(GUIDE_STATUS_OTHER, vm.rows().single().shownStatus)
            assertFalse(vm.rows().single().canRemove)
        }

    @Test
    fun `only the latest request of a guide may be asked again - and never a Seero one`() =
        runViewModelTest {
            val guide = sampleGuide()
            val list =
                listOf(
                    sampleAssignment(id = "new", guide = guide, status = GuideAssignmentStatus.DECLINED),
                    sampleAssignment(id = "old", guide = guide, status = GuideAssignmentStatus.EXPIRED),
                    sampleAssignment(id = "seero", guide = sampleGuide(id = "g5"), status = GuideAssignmentStatus.DECLINED, kind = "SEERO"),
                )
            val vm = viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(list) }))
            assertEquals(listOf("new"), vm.rows().filter { it.canAskAgain }.map { it.assignment.id })
        }

    @Test
    fun `on a date that is not open nothing can be asked`() =
        runViewModelTest {
            val workspace =
                FakeHostWorkspaceRepository(departure = { AppResult.Success(sampleDeparture(status = HostDepartureStatus.CANCELLED)) })
            val vm = viewModel(workspace = workspace)
            vm.openAsk()
            assertNull(vm.uiState.value.ask)
            assertTrue(vm.rows().none { it.canAskAgain })
        }

    @Test
    fun `once the bus has left an open date offers no ask - no ask again and no seero list`() =
        runViewModelTest {
            // 06:00 Cairo on the day: an hour after the bus left; the date is still OPEN on the server.
            val started = Instant.parse("2026-11-21T04:00:00Z")
            val declined = sampleAssignment(status = GuideAssignmentStatus.DECLINED)
            val guides = FakeHostGuidesRepository(departureGuides = { AppResult.Success(listOf(declined)) })
            val vm = viewModel(guides, now = started)
            val facts = assertNotNull(vm.uiState.value.loaded).facts
            assertTrue(facts.open && facts.started)
            assertFalse(facts.canAsk)
            assertFalse(vm.rows().single().canAskAgain)
            vm.openAsk()
            assertNull(vm.uiState.value.ask)
            vm.askAgain(declined)
            assertNull(vm.uiState.value.ask)
            // The Seero tab lives in the ask sheet: with no sheet, the Seero list is never read.
            vm.onAskTab(AskTab.Seero)
            runCurrent()
            assertEquals(0, guides.offerReads)
        }

    @Test
    fun `just before the bus leaves an open date can still be asked`() =
        runViewModelTest {
            val vm = viewModel(now = Instant.parse("2026-11-21T02:59:00Z"))
            assertTrue(assertNotNull(vm.uiState.value.loaded).facts.canAsk)
            vm.openAsk()
            assertNotNull(vm.uiState.value.ask)
        }

    @Test
    fun `another hosts date reads not available and a suspended host is told so`() =
        runViewModelTest {
            val forbidden = viewModel(FakeHostGuidesRepository(departureGuides = { apiError(ApiErrorCodes.FORBIDDEN, 403) }))
            assertEquals(GuidesLoad.NotAvailable, forbidden.uiState.value.load)
            val suspended =
                viewModel(
                    workspace =
                        FakeHostWorkspaceRepository(
                            departure = { apiError(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.HOST_SUSPENDED) },
                        ),
                )
            assertEquals(GuidesLoad.Suspended, suspended.uiState.value.load)
        }

    @Test
    fun `host modes sign-in ending sends the screen back`() =
        runViewModelTest {
            val workspace = FakeHostWorkspaceRepository()
            val vm = viewModel(workspace = workspace)
            workspace.sessionFlow.value = SessionState.SignedOut
            runCurrent()
            assertTrue(vm.uiState.value.signedOut)
        }

    // ---------- own guide ----------

    @Test
    fun `a guide found by invite code is asked with that code and the fee in piastres`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            vm.openAsk()
            runCurrent()
            assertEquals(
                listOf("g8"),
                vm.uiState.value.ask
                    ?.yourGuides
                    ?.map { it.id },
            )
            vm.onQuery(" k7m2-qx ")
            vm.search()
            runCurrent()
            assertEquals(listOf<GuideQuery>(GuideQuery.Code("K7M2QX")), guides.lookups)
            val found =
                assertNotNull(
                    vm.uiState.value.ask
                        ?.found,
                ).single()
            vm.pickOwn(found, byCode = true)
            vm.onFee("٤٥٠٫٥")
            vm.onPaidThroughSeero(false)
            val reads = guides.listReads
            vm.askOwn()
            runCurrent()
            assertEquals(listOf<GuideAsk>(GuideAsk.Own("g9", 45050, paidThroughSeero = false, inviteCode = "K7M2QX")), guides.asked)
            assertNull(vm.uiState.value.ask)
            assertEquals(GuidesNotice.Asked("Karim Adel", seero = false), vm.uiState.value.notice)
            assertEquals(reads + 1, guides.listReads)
        }

    @Test
    fun `a guide picked from your guides is asked without a code and without a fee`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            vm.openAsk()
            runCurrent()
            vm.pickOwn(sampleGuide(id = "g8", name = "Mona Fathy"), byCode = false)
            vm.askOwn()
            runCurrent()
            assertEquals(listOf<GuideAsk>(GuideAsk.Own("g8", null, paidThroughSeero = true, inviteCode = null)), guides.asked)
        }

    @Test
    fun `what is neither a code nor a mobile number is refused before any lookup`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            vm.openAsk()
            vm.search()
            assertEquals(
                GuideQueryProblem.Required,
                vm.uiState.value.ask
                    ?.queryProblem,
            )
            vm.onQuery("hello")
            vm.search()
            runCurrent()
            assertEquals(
                GuideQueryProblem.Invalid,
                vm.uiState.value.ask
                    ?.queryProblem,
            )
            assertTrue(guides.lookups.isEmpty())
            vm.onQuery("+20 100 123 4567")
            vm.search()
            runCurrent()
            assertEquals(listOf<GuideQuery>(GuideQuery.Phone("01001234567")), guides.lookups)
        }

    @Test
    fun `a fee that is not an amount is said under the field and nothing is asked`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            vm.askAgain(sampleAssignment(status = GuideAssignmentStatus.DECLINED))
            vm.onFee("12.345")
            vm.askOwn()
            runCurrent()
            assertTrue(assertNotNull(vm.uiState.value.ask).feeInvalid)
            assertTrue(guides.asked.isEmpty())
        }

    @Test
    fun `a Seero guide asked by phone as an own guide is pointed to the Seero list or their code`() =
        runViewModelTest {
            val guides =
                FakeHostGuidesRepository(assign = { _, _ -> apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.GUIDE_SEERO_ONLY) })
            val vm = viewModel(guides)
            vm.openAsk()
            vm.pickOwn(sampleGuide(id = "g7", name = "Laila", seeroGuide = true), byCode = false)
            vm.askOwn()
            runCurrent()
            val sheet = assertNotNull(vm.uiState.value.ask)
            assertEquals(GuideProblem.SeeroOnly("Laila"), sheet.problem)
            assertFalse(sheet.asking)
        }

    @Test
    fun `refusals of an ask read from their code and reason`() =
        runViewModelTest {
            val cases =
                listOf(
                    apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.GUIDE_NOT_AVAILABLE) to GuideProblem.NotAvailable("Mona"),
                    apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.GUIDE_ALREADY_ASSIGNED) to GuideProblem.AlreadyAssigned("Mona"),
                    apiError(ApiErrorCodes.NOT_FOUND, 404) to GuideProblem.GuideGone,
                    apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) to GuideProblem.NotOpen,
                    apiError(ApiErrorCodes.VALIDATION_FAILED, 400) to GuideProblem.FeeRejected,
                    apiError(ApiErrorCodes.RATE_LIMITED, 429) to GuideProblem.TooSoon(null),
                )
            cases.forEach { (failure, expected) ->
                val vm = viewModel(FakeHostGuidesRepository(assign = { _, _ -> failure }))
                vm.askAgain(sampleAssignment(guide = sampleGuide(name = "Mona"), status = GuideAssignmentStatus.DECLINED))
                vm.onFee("500")
                vm.askOwn()
                runCurrent()
                assertEquals(
                    expected,
                    vm.uiState.value.ask
                        ?.problem,
                )
            }
        }

    // ---------- Seero guide ----------

    @Test
    fun `a Seero guide is asked at the day rate shown - and the notice says Seero pays them`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            vm.openAsk()
            vm.onAskTab(AskTab.Seero)
            runCurrent()
            val offer =
                assertIs<OffersLoad.Loaded>(
                    vm.uiState.value.ask
                        ?.offers,
                ).offers.first()
            vm.pickOffer(offer)
            vm.askSeero()
            runCurrent()
            assertEquals(listOf<GuideAsk>(GuideAsk.Seero("s1", 80000)), guides.asked)
            assertEquals(GuidesNotice.Asked("Youssef Kamal", seero = true), vm.uiState.value.notice)
        }

    @Test
    fun `a changed price asks nothing - reads the list again and goes back to it with the reason`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository(assign = { _, _ -> apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.PRICE_CHANGED) })
            val vm = viewModel(guides)
            vm.openAsk()
            vm.onAskTab(AskTab.Seero)
            runCurrent()
            vm.pickOffer(sampleOffers().first())
            vm.askSeero()
            runCurrent()
            val sheet = assertNotNull(vm.uiState.value.ask)
            assertNull(sheet.offer)
            assertEquals(GuideProblem.PriceChanged("Youssef Kamal"), sheet.problem)
            assertEquals(2, guides.offerReads)
            assertIs<OffersLoad.Loaded>(sheet.offers)
        }

    @Test
    fun `a date that is not open says so on the Seero tab`() =
        runViewModelTest {
            val vm = viewModel(FakeHostGuidesRepository(seeroGuides = { apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) }))
            vm.openAsk()
            vm.onAskTab(AskTab.Seero)
            runCurrent()
            assertEquals(
                OffersLoad.NotOpen,
                vm.uiState.value.ask
                    ?.offers,
            )
        }

    // ---------- remove ----------

    @Test
    fun `a removal names the guide - confirms - and reads the list again`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides)
            val row = vm.rows().first()
            vm.openRemove(row.assignment)
            val reads = guides.listReads
            vm.confirmRemove()
            runCurrent()
            assertEquals(listOf("g1"), guides.removed)
            assertNull(vm.uiState.value.removal)
            assertEquals(GuidesNotice.Removed("سلمى عادل"), vm.uiState.value.notice)
            assertEquals(reads + 1, guides.listReads)
        }

    @Test
    fun `a removal once the trip started is said in its own words`() =
        runViewModelTest {
            val vm = viewModel(FakeHostGuidesRepository(remove = { _, _ -> apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) }))
            vm.openRemove(vm.rows().first().assignment)
            vm.confirmRemove()
            runCurrent()
            assertEquals(GuideProblem.RemoveNotOpen, vm.uiState.value.problem)
        }

    // ---------- after the date ----------

    @Test
    fun `after the date an accepted guide can be rated and reported for any reason`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides, now = afterDate)
            val accepted = vm.rows().first()
            assertTrue(accepted.canRate)
            assertEquals(GuideReportReason.ALL, accepted.reportReasons)
            // The bus has left: the server refuses a removal, so none is offered.
            assertFalse(accepted.canRemove)

            vm.openRating(accepted.assignment)
            assertFalse(assertNotNull(vm.uiState.value.rating).canSend)
            vm.onStars(4)
            vm.onRatingNote("  On time and kind  ")
            vm.sendRating()
            runCurrent()
            assertEquals(listOf<Triple<String, Int, String?>>(Triple("a1", 4, "On time and kind")), guides.ratings)
            assertEquals(GuidesNotice.Rated("سلمى عادل"), vm.uiState.value.notice)

            vm.openReport(accepted)
            vm.onReportReason(GuideReportReason.LATE)
            vm.sendReport()
            runCurrent()
            assertEquals(listOf<Triple<String, String, String?>>(Triple("a1", GuideReportReason.LATE, null)), guides.reports)
            assertEquals(GuidesNotice.Reported("سلمى عادل"), vm.uiState.value.notice)
        }

    @Test
    fun `a report reads the list again like every other change`() =
        runViewModelTest {
            val guides = FakeHostGuidesRepository()
            val vm = viewModel(guides, now = afterDate)
            vm.openReport(vm.rows().first())
            vm.onReportReason(GuideReportReason.LATE)
            val reads = guides.listReads
            vm.sendReport()
            runCurrent()
            assertEquals(reads + 1, guides.listReads)
        }

    @Test
    fun `a rating past its edit window is shown but not offered again`() =
        runViewModelTest {
            val rated = sampleAssignment(rating = HostGuideRatingDto(5, null, "2026-11-15T10:00:00Z", "2026-11-22T10:00:00Z"))
            val vm = viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(listOf(rated)) }), now = afterDate)
            assertFalse(vm.rows().single().canRate)
        }

    @Test
    fun `a guide removed under a day before the start can be reported only as a no-show or late`() =
        runViewModelTest {
            val late =
                sampleAssignment(
                    status = GuideAssignmentStatus.REMOVED,
                    respondedAt = "2026-11-19T12:00:00Z",
                    // 04:00 Cairo on the day, an hour before the bus.
                    endedAt = "2026-11-21T02:00:00Z",
                )
            val early = late.copy(id = "a9", endedAt = "2026-11-19T20:00:00Z")
            val vm = viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(listOf(late, early)) }), now = afterDate)
            val (lateRow, earlyRow) = vm.rows()
            assertEquals(GuideReportReason.LATE_LEAVE, lateRow.reportReasons)
            assertTrue(earlyRow.reportReasons.isEmpty())
            vm.openReport(lateRow)
            vm.onReportReason(GuideReportReason.SAFETY)
            assertNull(
                vm.uiState.value.report
                    ?.reason,
            )
        }

    @Test
    fun `rating and report refusals read from their reasons`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeHostGuidesRepository(
                        rate = { _, _, _ -> apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.RATING_TOO_EARLY) },
                        report = { _, _, _ -> apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.GUIDE_REPORT_OPEN) },
                    ),
                    now = afterDate,
                )
            val row = vm.rows().first()
            vm.openRating(row.assignment)
            vm.onStars(3)
            vm.sendRating()
            runCurrent()
            assertEquals(
                GuideProblem.RatingTooEarly,
                vm.uiState.value.rating
                    ?.problem,
            )
            vm.closeRating()
            vm.openReport(row)
            vm.onReportReason(GuideReportReason.OTHER)
            vm.sendReport()
            runCurrent()
            assertEquals(
                GuideProblem.ReportOpen,
                vm.uiState.value.report
                    ?.problem,
            )
        }

    @Test
    fun `nothing is rated or reported on a date called off`() =
        runViewModelTest {
            val workspace =
                FakeHostWorkspaceRepository(departure = { AppResult.Success(sampleDeparture(status = HostDepartureStatus.CANCELLED)) })
            val vm = viewModel(FakeHostGuidesRepository(departureGuides = { AppResult.Success(sampleAssignments()) }), workspace, afterDate)
            assertTrue(vm.rows().none { it.canRate || it.reportReasons.isNotEmpty() })
        }
}
