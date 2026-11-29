package de.drehtuer.nextrss.domain.login

import de.drehtuer.nextrss.domain.account.Credentials
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Runs the [LoginStateMachine]: applies events, and carries out the effects of each transition with [service].
 * The UI observes [state] and opens every URL of [browserRequests] in the phone's browser.
 */
class LoginController(
    private val machine: LoginStateMachine,
    private val service: LoginFlowService,
    private val onCredentials: suspend (Credentials) -> Unit,
    private val scope: CoroutineScope,
    initial: LoginState = LoginState.EnteringUrl(),
) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<LoginState> = mutableState.asStateFlow()

    private val browser = Channel<String>(Channel.BUFFERED)

    /** Each URL is delivered once, to one collector. */
    val browserRequests: Flow<String> = browser.receiveAsFlow()

    private val lock = Any()

    /** Applies [event]; events from the UI and from finished requests may arrive on different threads. */
    fun dispatch(event: LoginEvent) {
        val effects = synchronized(lock) {
            val transition = machine.transition(mutableState.value, event)
            mutableState.value = transition.state
            transition.effects
        }
        effects.forEach(::run)
    }

    private fun run(effect: LoginEffect) {
        when (effect) {
            is LoginEffect.Initiate -> scope.launch {
                val event = when (val result = service.initiate(effect.serverUrl)) {
                    is InitiateResult.Started -> LoginEvent.InitiateSucceeded(result.start)
                    is InitiateResult.Failed -> LoginEvent.InitiateFailed(result.failure)
                }
                dispatch(event)
            }
            is LoginEffect.Poll -> scope.launch { dispatch(LoginEvent.PollFinished(service.poll(effect.start))) }
            is LoginEffect.OpenBrowser -> browser.trySend(effect.url)
            is LoginEffect.StoreCredentials -> scope.launch { onCredentials(effect.credentials) }
        }
    }
}
