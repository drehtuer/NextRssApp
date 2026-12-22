package de.drehtuer.nextrss.ui.login

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.login.LoginController
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.domain.login.LoginState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Runs :domain's [LoginController] for the login screen and keeps its state across process death. */
class LoginViewModel(container: AppContainer, saved: SavedStateHandle, serverUrl: String?) : ViewModel() {
    private val controller = LoginController(
        machine = container.loginStateMachine,
        service = container.loginFlowService,
        onCredentials = container::loggedIn,
        scope = viewModelScope,
        initial = LoginStateSaver.restore(saved) ?: LoginState.EnteringUrl.forServer(serverUrl.orEmpty()),
    )

    val state: StateFlow<LoginState> = controller.state

    /** The login pages to open in the phone's browser. */
    val browserRequests: Flow<String> = controller.browserRequests

    init {
        viewModelScope.launch { state.collect { LoginStateSaver.save(saved, it) } }
    }

    fun dispatch(event: LoginEvent) = controller.dispatch(event)
}
