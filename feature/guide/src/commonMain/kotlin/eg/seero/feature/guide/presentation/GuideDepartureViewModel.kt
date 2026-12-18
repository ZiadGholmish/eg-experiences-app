package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.data.GuideWorkRepository
import eg.seero.feature.guide.data.guideRefusal
import eg.seero.feature.guide.model.GuideDepartureDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

internal data class GuideDepartureUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    /** Suspended, or no longer one of the guide's accepted dates: the page says so and shows nothing of the date. */
    val refusal: GuideRefusal? = null,
    val departure: GuideDepartureDto? = null,
    /**
     * Outside `phonesShownFrom`..`phonesShownUntil`: the server sent no phones, and the page says when they show. Judged
     * when the answer lands (the page is read again on every return).
     */
    val phonesHidden: Boolean = false,
    val signedOut: Boolean = false,
)

/**
 * One date the guide accepted (MG-M2, `getGuideDeparture`): the trip and its times, where to stand, the host's contact,
 * the date's WhatsApp group, and who is on the bus with whether they boarded. Read again on every return (from the
 * scanner above all). Online only: offline scanning and a kept copy are M5-M6 (user, 2026-12-10).
 */
internal class GuideDepartureViewModel(
    private val departureId: String,
    private val repository: GuideWorkRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideDepartureUiState())
    val uiState: StateFlow<GuideDepartureUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                // The manifest holds travellers' phones: nothing of it stays once nobody is signed in.
                if (out) _uiState.value = GuideDepartureUiState(loading = false, signedOut = true)
            }
        }
        load()
    }

    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = it.departure == null && it.refusal == null, loadError = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.departure(departureId)
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success ->
                    _uiState.update {
                        it.copy(loading = false, refusal = null, departure = result.data, phonesHidden = result.data.phonesHidden())
                    }
                is AppResult.Failure -> {
                    val refusal = result.error.guideRefusal()
                    _uiState.update {
                        when {
                            // Unassigned or suspended: what was on screen goes too (the guide lost access at once, MG Q6).
                            refusal != GuideRefusal.Other -> GuideDepartureUiState(loading = false, refusal = refusal)
                            // A failed re-read keeps the manifest on screen.
                            it.departure != null -> it.copy(loading = false)
                            else -> it.copy(loading = false, loadError = result.error)
                        }
                    }
                }
            }
        }
    }

    private fun GuideDepartureDto.phonesHidden(): Boolean {
        val now = clock.now()
        val from = parseInstant(phonesShownFrom) ?: return false
        val until = parseInstant(phonesShownUntil) ?: return false
        return now < from || now >= until
    }
}
