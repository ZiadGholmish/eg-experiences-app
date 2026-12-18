package eg.seero.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.feature.settings.data.AppUpdateController
import eg.seero.feature.settings.data.AppUpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** What the update screen and banner draw (MU-M1): the app-level [AppUpdateState]. */
internal data class AppUpdateUiState(
    val update: AppUpdateState = AppUpdateState.None,
)

/**
 * The update screen and banner (MU-M1) over one Compose root (Android has one, iOS one per tab): the app-level state
 * from [AppUpdateController], and the banner's answer written back to it.
 */
internal class AppUpdateViewModel(
    private val controller: AppUpdateController,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppUpdateUiState(controller.state.value))
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    init {
        controller.state
            .onEach { update -> _uiState.update { it.copy(update = update) } }
            .launchIn(viewModelScope)
    }

    /** "Update" or "Not now" on [version]'s banner: either way it does not show again for that version. */
    fun answerOffer(version: String) {
        controller.answerOffer(version)
    }
}
