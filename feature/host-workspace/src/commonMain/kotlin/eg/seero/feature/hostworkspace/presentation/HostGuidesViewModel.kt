package eg.seero.feature.hostworkspace.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.common.text.codePointLength
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.data.GuideAsk
import eg.seero.feature.hostworkspace.data.GuideQuery
import eg.seero.feature.hostworkspace.data.HostGuidesRepository
import eg.seero.feature.hostworkspace.data.HostRefusal
import eg.seero.feature.hostworkspace.data.HostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.hostRefusal
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.model.HostGuideDto
import eg.seero.feature.hostworkspace.model.SeeroGuideOfferDto
import eg.seero.feature.hostworkspace.presentation.components.cairoDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The date and its guides, or why they are not shown. */
internal sealed interface GuidesLoad {
    data object Loading : GuidesLoad

    data class Loaded(
        val departure: HostDepartureDto,
        val rows: List<GuideRow>,
        val facts: DateFacts,
    ) : GuidesLoad

    /** FORBIDDEN or NOT_FOUND alike: another host's date or none at all. */
    data object NotAvailable : GuidesLoad

    data object Suspended : GuidesLoad

    data class Failed(
        val error: AppError,
    ) : GuidesLoad
}

/** A line over the list after something happened. */
internal sealed interface GuidesNotice {
    val name: String

    /** Asked; [seero]: a Seero guide (paid through Seero at the price shown). */
    data class Asked(
        override val name: String,
        val seero: Boolean,
    ) : GuidesNotice

    data class Removed(
        override val name: String,
    ) : GuidesNotice

    data class Rated(
        override val name: String,
    ) : GuidesNotice

    data class Reported(
        override val name: String,
    ) : GuidesNotice
}

/** Why asking, removing, rating or reporting did not happen: from the error's code and reason only. */
internal sealed interface GuideProblem {
    data class NotAvailable(
        val name: String,
    ) : GuideProblem

    data class AlreadyAssigned(
        val name: String,
    ) : GuideProblem

    /** NOT_FOUND on the ask: an unknown or suspended guide. */
    data object GuideGone : GuideProblem

    /** DEPARTURE_NOT_OPEN on the ask or the Seero list: called off, completed or started. */
    data object NotOpen : GuideProblem

    /** DEPARTURE_NOT_OPEN on a removal: the trip has started. */
    data object RemoveNotOpen : GuideProblem

    /** GUIDE_SEERO_ONLY: an approved Seero guide; ask with their code, or from the Seero guides. */
    data class SeeroOnly(
        val name: String,
    ) : GuideProblem

    /** GUIDE_NOT_SEERO: no longer a Seero guide with a rate; the list was read again. */
    data class NotSeero(
        val name: String,
    ) : GuideProblem

    /** PRICE_CHANGED: the day rate moved since the list; it was read again with the new price. */
    data class PriceChanged(
        val name: String,
    ) : GuideProblem

    /** VALIDATION_FAILED on an OWN ask: the fee was refused (above Seero's maximum). */
    data object FeeRejected : GuideProblem

    data object RatingTooEarly : GuideProblem

    data object RatingLocked : GuideProblem

    data object ReportTooEarly : GuideProblem

    data object ReportOpen : GuideProblem

    /** ASSIGNMENT_CLOSED on a rating or report: the request is not one that can be (any more). */
    data object Closed : GuideProblem

    /** RATE_LIMITED: [at] from `retryAfter`, null when the server gave none. */
    data class TooSoon(
        val at: Instant?,
    ) : GuideProblem

    data class Other(
        val error: AppError,
    ) : GuideProblem
}

internal enum class AskTab { Own, Seero }

/** The Seero guides free on the date (`listAvailableSeeroGuides`). */
internal sealed interface OffersLoad {
    data object Loading : OffersLoad

    data class Loaded(
        val offers: List<SeeroGuideOfferDto>,
    ) : OffersLoad

    /** DEPARTURE_NOT_OPEN: not open, or started. */
    data object NotOpen : OffersLoad

    data class Failed(
        val problem: GuideProblem,
    ) : OffersLoad
}

/** A guide picked as the host's own, before the fee. [inviteCode]: the code they were found by, sent with the ask. */
internal data class OwnPick(
    val guide: HostGuideDto,
    val inviteCode: String? = null,
)

/** "Ask a guide": the host's own guide (search, quick picks, fee) or a Seero guide (list, price, confirm). */
internal data class AskSheet(
    val tab: AskTab = AskTab.Own,
    // ---- own ----
    val query: String = "",
    val queryProblem: GuideQueryProblem? = null,
    val searching: Boolean = false,
    /** The last lookup's answer; null before one. */
    val found: List<HostGuideDto>? = null,
    val foundByCode: String? = null,
    /** "Your guides": null while loading; empty when none (or the read failed: quick picks are a convenience). */
    val yourGuides: List<HostGuideDto>? = null,
    val pick: OwnPick? = null,
    val fee: String = "",
    val feeInvalid: Boolean = false,
    /** Applies only with a fee (MGP-B1: on by default when one is entered). */
    val paidThroughSeero: Boolean = true,
    // ---- seero ----
    val offers: OffersLoad = OffersLoad.Loading,
    val offer: SeeroGuideOfferDto? = null,
    // ---- both ----
    val asking: Boolean = false,
    val problem: GuideProblem? = null,
)

internal data class RemoveConfirm(
    val assignment: HostGuideAssignmentDto,
    val sending: Boolean = false,
)

internal data class RatingForm(
    val assignmentId: String,
    val name: String,
    /** 0: none picked yet. */
    val stars: Int = 0,
    val note: String = "",
    /** A rating changed rather than given. */
    val editing: Boolean = false,
    val sending: Boolean = false,
    val problem: GuideProblem? = null,
) {
    val noteLength: Int get() = note.trim().codePointLength()
    val noteTooLong: Boolean get() = noteLength > NOTE_MAX
    val canSend: Boolean get() = stars in 1..MAX_STARS && !noteTooLong && !sending

    companion object {
        /** openapi `RateGuideRequest.note.maxLength`. */
        const val NOTE_MAX = 500
        const val MAX_STARS = 5
    }
}

internal data class ReportForm(
    val assignmentId: String,
    val name: String,
    val reasons: List<String>,
    val reason: String? = null,
    val note: String = "",
    val sending: Boolean = false,
    val problem: GuideProblem? = null,
) {
    val noteLength: Int get() = note.trim().codePointLength()
    val noteTooLong: Boolean get() = noteLength > NOTE_MAX
    val canSend: Boolean get() = reason != null && !noteTooLong && !sending

    companion object {
        /** openapi `ReportGuideRequest.note.maxLength` (`guide.report.max-note`). */
        const val NOTE_MAX = 1000
    }
}

internal data class HostGuidesUiState(
    val load: GuidesLoad = GuidesLoad.Loading,
    val refreshing: Boolean = false,
    val notice: GuidesNotice? = null,
    /** A removal's refusal, said on the list. */
    val problem: GuideProblem? = null,
    val ask: AskSheet? = null,
    val removal: RemoveConfirm? = null,
    val rating: RatingForm? = null,
    val report: ReportForm? = null,
    /** Host mode's sign-in ended: the screen goes back. */
    val signedOut: Boolean = false,
) {
    val loaded: GuidesLoad.Loaded? get() = load as? GuidesLoad.Loaded
}

/**
 * The guides of one of the host's dates (HG-M1; the web's MG-W1 Guides card plus MGP-B1 and MGV-B1): who was asked and
 * what each answered (`listDepartureGuides`), asking the host's own guide (found by invite code or phone, or picked from
 * "Your guides", with an optional fee paid through Seero or not) or a Seero guide at the price shown (sent back as
 * `expectedDayRatePiastres`, so a changed rate is PRICE_CHANGED and nothing is asked), removing one, and after the date
 * rating and reporting the guide. The list is read again after every change and every refusal: the server's is the truth.
 */
internal class HostGuidesViewModel(
    private val departureId: String,
    private val workspace: HostWorkspaceRepository,
    private val guides: HostGuidesRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HostGuidesUiState())
    val uiState: StateFlow<HostGuidesUiState> = _uiState.asStateFlow()

    private var loading: Job? = null

    init {
        viewModelScope.launch {
            workspace.session.collect { session ->
                if (session is SessionState.SignedOut) _uiState.update { it.copy(signedOut = true) }
            }
        }
        reload()
    }

    /** Reads the date and its guides again (first open, a return, "Try again", after every change or refusal). */
    fun reload() {
        loading?.cancel()
        _uiState.update { it.copy(refreshing = it.load is GuidesLoad.Loaded) }
        loading =
            viewModelScope.launch {
                val date = async { workspace.departure(departureId) }
                val list = async { guides.departureGuides(departureId) }
                val departure = date.await()
                val assignments = list.await()
                val load =
                    when {
                        departure is AppResult.Failure -> failedLoad(departure.error)
                        assignments is AppResult.Failure -> failedLoad(assignments.error)
                        else -> {
                            val now = clock.now()
                            val d = (departure as AppResult.Success).data
                            val facts = d.facts(now)
                            GuidesLoad.Loaded(d, guideRows((assignments as AppResult.Success).data, facts, now), facts)
                        }
                    }
                _uiState.update { it.copy(load = load, refreshing = false) }
            }
    }

    private fun failedLoad(error: AppError): GuidesLoad =
        when (error.hostRefusal()) {
            HostRefusal.Suspended -> GuidesLoad.Suspended
            HostRefusal.NotAvailable -> GuidesLoad.NotAvailable
            // A failed re-read keeps the list on screen rather than blanking it.
            HostRefusal.Other -> _uiState.value.load.takeIf { it is GuidesLoad.Loaded } ?: GuidesLoad.Failed(error)
        }

    fun dismissNotice() = _uiState.update { it.copy(notice = null, problem = null) }

    // ---------- ask ----------

    fun openAsk() {
        if (_uiState.value.loaded
                ?.facts
                ?.canAsk != true
        ) {
            return
        }
        _uiState.update { it.copy(ask = AskSheet(), notice = null, problem = null) }
        loadYourGuides()
    }

    /** "Ask again" on an OWN row: straight to the fee, for that guide (they were the host's own before: no code needed). */
    fun askAgain(assignment: HostGuideAssignmentDto) {
        if (_uiState.value.loaded
                ?.facts
                ?.canAsk != true
        ) {
            return
        }
        _uiState.update { it.copy(ask = AskSheet(pick = OwnPick(assignment.guide)), notice = null, problem = null) }
    }

    fun closeAsk() {
        if (_uiState.value.ask?.asking == true) return
        _uiState.update { it.copy(ask = null) }
    }

    fun onAskTab(tab: AskTab) {
        val sheet = _uiState.value.ask ?: return
        if (sheet.asking || sheet.tab == tab) return
        updateAsk { it.copy(tab = tab, problem = null) }
        if (tab == AskTab.Seero && sheet.offers !is OffersLoad.Loaded) loadOffers()
    }

    fun onQuery(value: String) = updateAsk { it.copy(query = value, queryProblem = null) }

    /** Looks the guide up, only on the host's press (rate-limited per host), after reading what was typed. */
    fun search() {
        val sheet = _uiState.value.ask ?: return
        if (sheet.searching) return
        val query =
            readGuideQuery(sheet.query).getOrElse { error ->
                updateAsk { it.copy(queryProblem = (error as GuideQueryError).problem) }
                return
            }
        updateAsk { it.copy(searching = true, queryProblem = null, problem = null) }
        viewModelScope.launch {
            when (val result = guides.lookup(query)) {
                is AppResult.Success ->
                    updateAsk { it.copy(searching = false, found = result.data, foundByCode = (query as? GuideQuery.Code)?.code) }
                is AppResult.Failure -> {
                    val error = result.error
                    if (error is AppError.Api && error.code == ApiErrorCodes.VALIDATION_FAILED) {
                        updateAsk { it.copy(searching = false, found = null, queryProblem = GuideQueryProblem.Invalid) }
                    } else {
                        updateAsk { it.copy(searching = false, found = null, problem = limitOrOther(error)) }
                    }
                }
            }
        }
    }

    /** A guide found by the search (with its code, if found by one) or picked from "Your guides". */
    fun pickOwn(
        guide: HostGuideDto,
        byCode: Boolean,
    ) = updateAsk {
        if (it.asking) {
            it
        } else {
            it.copy(
                pick = OwnPick(guide, if (byCode) it.foundByCode else null),
                fee = "",
                feeInvalid = false,
                problem = null,
            )
        }
    }

    fun unpickOwn() {
        val sheet = _uiState.value.ask ?: return
        if (sheet.asking) return
        updateAsk { it.copy(pick = null, problem = null) }
        // Opened from "Ask again": the quick picks were never read.
        if (sheet.yourGuides == null) loadYourGuides()
    }

    fun onFee(value: String) = updateAsk { it.copy(fee = value, feeInvalid = false, problem = null) }

    fun onPaidThroughSeero(value: Boolean) = updateAsk { it.copy(paidThroughSeero = value) }

    fun askOwn() {
        val sheet = _uiState.value.ask ?: return
        val pick = sheet.pick ?: return
        if (sheet.asking) return
        val fee =
            readFeePiastres(sheet.fee).getOrElse {
                updateAsk { it.copy(feeInvalid = true) }
                return
            }
        ask(pick.guide.name, GuideAsk.Own(pick.guide.id, fee, sheet.paidThroughSeero, pick.inviteCode))
    }

    fun pickOffer(offer: SeeroGuideOfferDto) = updateAsk { if (it.asking) it else it.copy(offer = offer, problem = null) }

    fun unpickOffer() = updateAsk { if (it.asking) it else it.copy(offer = null, problem = null) }

    fun askSeero() {
        val sheet = _uiState.value.ask ?: return
        val offer = sheet.offer ?: return
        if (sheet.asking) return
        // The rate as shown, never one worked out here: none sent when the server gave no piastres (rule 7).
        ask(offer.guide.name, GuideAsk.Seero(offer.guide.id, offer.dayRate.amountPiastres))
    }

    private fun ask(
        name: String,
        ask: GuideAsk,
    ) {
        updateAsk { it.copy(asking = true, problem = null) }
        viewModelScope.launch {
            when (val result = guides.assign(departureId, ask)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(ask = null, notice = GuidesNotice.Asked(name, ask is GuideAsk.Seero)) }
                }
                is AppResult.Failure -> {
                    val problem = askProblem(result.error, name, ask)
                    updateAsk { sheet ->
                        when (problem) {
                            // The Seero list changed under the host: back to it, read again, with the reason above it.
                            is GuideProblem.PriceChanged, is GuideProblem.NotSeero ->
                                sheet.copy(asking = false, offer = null, problem = problem)
                            is GuideProblem.NotAvailable, GuideProblem.GuideGone ->
                                if (ask is GuideAsk.Seero) {
                                    sheet.copy(asking = false, offer = null, problem = problem)
                                } else {
                                    sheet.copy(asking = false, problem = problem)
                                }
                            GuideProblem.FeeRejected -> sheet.copy(asking = false, feeInvalid = true, problem = problem)
                            else -> sheet.copy(asking = false, problem = problem)
                        }
                    }
                    if (ask is GuideAsk.Seero) loadOffers()
                }
            }
            reload()
        }
    }

    private fun askProblem(
        error: AppError,
        name: String,
        ask: GuideAsk,
    ): GuideProblem {
        if (error !is AppError.Api) return GuideProblem.Other(error)
        return when {
            error.code == ApiErrorCodes.CONFLICT ->
                when (error.reason) {
                    ApiErrorReasons.GUIDE_NOT_AVAILABLE -> GuideProblem.NotAvailable(name)
                    ApiErrorReasons.GUIDE_ALREADY_ASSIGNED -> GuideProblem.AlreadyAssigned(name)
                    ApiErrorReasons.GUIDE_SEERO_ONLY -> GuideProblem.SeeroOnly(name)
                    ApiErrorReasons.GUIDE_NOT_SEERO -> GuideProblem.NotSeero(name)
                    ApiErrorReasons.PRICE_CHANGED -> GuideProblem.PriceChanged(name)
                    else -> GuideProblem.Other(error)
                }
            error.code == ApiErrorCodes.NOT_FOUND -> GuideProblem.GuideGone
            error.code == ApiErrorCodes.DEPARTURE_NOT_OPEN -> GuideProblem.NotOpen
            error.code == ApiErrorCodes.VALIDATION_FAILED && ask is GuideAsk.Own && ask.feePiastres != null -> GuideProblem.FeeRejected
            else -> limitOrOther(error)
        }
    }

    private fun loadYourGuides() {
        viewModelScope.launch {
            val picks = (guides.yourGuides(cairoDate(clock.now())) as? AppResult.Success)?.data.orEmpty()
            updateAsk { it.copy(yourGuides = picks) }
        }
    }

    private fun loadOffers() {
        updateAsk { it.copy(offers = OffersLoad.Loading) }
        viewModelScope.launch {
            val load =
                when (val result = guides.seeroGuides(departureId)) {
                    is AppResult.Success -> OffersLoad.Loaded(result.data)
                    is AppResult.Failure ->
                        if ((result.error as? AppError.Api)?.code == ApiErrorCodes.DEPARTURE_NOT_OPEN) {
                            OffersLoad.NotOpen
                        } else {
                            OffersLoad.Failed(limitOrOther(result.error))
                        }
                }
            updateAsk { it.copy(offers = load) }
        }
    }

    fun retryOffers() = loadOffers()

    // ---------- remove ----------

    fun openRemove(assignment: HostGuideAssignmentDto) =
        _uiState.update {
            it.copy(removal = RemoveConfirm(assignment), notice = null, problem = null)
        }

    fun closeRemove() {
        if (_uiState.value.removal?.sending == true) return
        _uiState.update { it.copy(removal = null) }
    }

    fun confirmRemove() {
        val removal = _uiState.value.removal ?: return
        if (removal.sending) return
        _uiState.update { it.copy(removal = removal.copy(sending = true)) }
        val guide = removal.assignment.guide
        viewModelScope.launch {
            val result = guides.remove(departureId, guide.id)
            _uiState.update {
                when (result) {
                    is AppResult.Success -> it.copy(removal = null, notice = GuidesNotice.Removed(guide.name))
                    is AppResult.Failure ->
                        it.copy(
                            removal = null,
                            problem =
                                if ((result.error as? AppError.Api)?.code == ApiErrorCodes.DEPARTURE_NOT_OPEN) {
                                    GuideProblem.RemoveNotOpen
                                } else {
                                    limitOrOther(result.error)
                                },
                        )
                }
            }
            reload()
        }
    }

    // ---------- rate ----------

    fun openRating(assignment: HostGuideAssignmentDto) {
        val rating = assignment.rating
        _uiState.update {
            it.copy(
                rating =
                    RatingForm(
                        assignmentId = assignment.id,
                        name = assignment.guide.name,
                        stars = rating?.stars ?: 0,
                        note = rating?.note.orEmpty(),
                        editing = rating != null,
                    ),
                notice = null,
                problem = null,
            )
        }
    }

    fun onStars(stars: Int) =
        updateRating { if (it.sending) it else it.copy(stars = stars.coerceIn(1, RatingForm.MAX_STARS), problem = null) }

    fun onRatingNote(value: String) = updateRating { it.copy(note = value, problem = null) }

    fun closeRating() {
        if (_uiState.value.rating?.sending == true) return
        _uiState.update { it.copy(rating = null) }
    }

    fun sendRating() {
        val form = _uiState.value.rating ?: return
        if (!form.canSend) return
        updateRating { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            when (val result = guides.rate(form.assignmentId, form.stars, form.note.trim().ifEmpty { null })) {
                is AppResult.Success -> _uiState.update { it.copy(rating = null, notice = GuidesNotice.Rated(form.name)) }
                is AppResult.Failure -> updateRating { it.copy(sending = false, problem = afterDateProblem(result.error)) }
            }
            reload()
        }
    }

    // ---------- report ----------

    fun openReport(row: GuideRow) {
        if (row.reportReasons.isEmpty()) return
        val a = row.assignment
        _uiState.update {
            it.copy(report = ReportForm(a.id, a.guide.name, row.reportReasons), notice = null, problem = null)
        }
    }

    fun onReportReason(reason: String) =
        updateReport {
            if (it.sending ||
                reason !in it.reasons
            ) {
                it
            } else {
                it.copy(reason = reason, problem = null)
            }
        }

    fun onReportNote(value: String) = updateReport { it.copy(note = value, problem = null) }

    fun closeReport() {
        if (_uiState.value.report?.sending == true) return
        _uiState.update { it.copy(report = null) }
    }

    fun sendReport() {
        val form = _uiState.value.report ?: return
        val reason = form.reason ?: return
        if (!form.canSend) return
        updateReport { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            when (val result = guides.report(form.assignmentId, reason, form.note.trim().ifEmpty { null })) {
                is AppResult.Success -> _uiState.update { it.copy(report = null, notice = GuidesNotice.Reported(form.name)) }
                is AppResult.Failure -> updateReport { it.copy(sending = false, problem = afterDateProblem(result.error)) }
            }
            // Like every other change: the server's list is the truth (a report may close what the row offers).
            reload()
        }
    }

    private fun afterDateProblem(error: AppError): GuideProblem {
        val api = error as? AppError.Api ?: return GuideProblem.Other(error)
        return when {
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.RATING_TOO_EARLY -> GuideProblem.RatingTooEarly
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.RATING_LOCKED -> GuideProblem.RatingLocked
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_REPORT_TOO_EARLY -> GuideProblem.ReportTooEarly
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_REPORT_OPEN -> GuideProblem.ReportOpen
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.ASSIGNMENT_CLOSED -> GuideProblem.Closed
            // A date called off: nothing about its guide can be rated or reported.
            api.code == ApiErrorCodes.DEPARTURE_NOT_OPEN -> GuideProblem.Closed
            api.code == ApiErrorCodes.NOT_FOUND -> GuideProblem.Closed
            else -> limitOrOther(error)
        }
    }

    // ---------- helpers ----------

    private fun limitOrOther(error: AppError): GuideProblem {
        val api = error as? AppError.Api
        return if (api?.code == ApiErrorCodes.RATE_LIMITED) {
            GuideProblem.TooSoon(api.retryAfterSeconds?.let { clock.now() + it.seconds })
        } else {
            GuideProblem.Other(error)
        }
    }

    private inline fun updateAsk(crossinline change: (AskSheet) -> AskSheet) =
        _uiState.update { state -> state.ask?.let { state.copy(ask = change(it)) } ?: state }

    private inline fun updateRating(crossinline change: (RatingForm) -> RatingForm) =
        _uiState.update { state -> state.rating?.let { state.copy(rating = change(it)) } ?: state }

    private inline fun updateReport(crossinline change: (ReportForm) -> ReportForm) =
        _uiState.update { state -> state.report?.let { state.copy(report = change(it)) } ?: state }
}
