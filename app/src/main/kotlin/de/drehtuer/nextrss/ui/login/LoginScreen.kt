package de.drehtuer.nextrss.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.login.LoginError
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.ui.theme.ScreenPadding

object LoginTags {
    const val URL_FIELD = "login-url"
    const val PROGRESS = "login-progress"
}

/** The login (nextcloud-auth spec): one layout per [LoginState]; every user action is a [LoginEvent]. */
@Composable
fun LoginScreen(state: LoginState, onEvent: (LoginEvent) -> Unit) {
    Scaffold { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(horizontal = ScreenPadding, vertical = 32.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.login_title), style = MaterialTheme.typography.headlineMedium)
            when (state) {
                is LoginState.EnteringUrl -> EnteringUrl(state, onEvent)
                is LoginState.Initiating -> Progress(R.string.login_connecting)
                is LoginState.WaitingForBrowser -> WaitingForBrowser(state, onEvent)
                is LoginState.Polling -> Progress(R.string.login_checking)
                is LoginState.Expired -> {
                    Text(stringResource(R.string.login_expired))
                    Button(onClick = { onEvent(LoginEvent.StartOver) }) { Text(stringResource(R.string.login_start_again)) }
                }
                is LoginState.LoggedIn -> Progress(R.string.login_logged_in)
            }
        }
    }
}

@Composable
private fun EnteringUrl(state: LoginState.EnteringUrl, onEvent: (LoginEvent) -> Unit) {
    OutlinedTextField(
        value = state.input,
        onValueChange = { onEvent(LoginEvent.UrlChanged(it)) },
        label = { Text(stringResource(R.string.login_url_label)) },
        placeholder = { Text(stringResource(R.string.login_url_hint)) },
        singleLine = true,
        isError = state.error != null,
        supportingText = state.error?.let { error -> { Text(stringResource(error.message())) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = { onEvent(LoginEvent.Submit) }),
        modifier = Modifier.fillMaxWidth().testTag(LoginTags.URL_FIELD),
    )
    Button(onClick = { onEvent(LoginEvent.Submit) }) { Text(stringResource(R.string.login_connect)) }
}

@Composable
private fun WaitingForBrowser(state: LoginState.WaitingForBrowser, onEvent: (LoginEvent) -> Unit) {
    Text(stringResource(R.string.login_waiting))
    if (state.notFinished) Text(stringResource(R.string.login_not_finished), style = MaterialTheme.typography.titleMedium)
    state.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
    Button(onClick = { onEvent(LoginEvent.CheckAgain) }) { Text(stringResource(R.string.login_check_again)) }
    OutlinedButton(onClick = { onEvent(LoginEvent.ReopenBrowser) }) { Text(stringResource(R.string.login_reopen_browser)) }
    TextButton(onClick = { onEvent(LoginEvent.StartOver) }) { Text(stringResource(R.string.login_start_over)) }
}

@Composable
private fun Progress(text: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        CircularProgressIndicator(Modifier.testTag(LoginTags.PROGRESS))
        Text(stringResource(text), modifier = Modifier.padding(top = 16.dp))
    }
}

private fun LoginError.message(): Int = when (this) {
    is LoginError.Url -> when (problem) {
        ServerUrl.Problem.EMPTY -> R.string.login_error_empty
        ServerUrl.Problem.NOT_HTTPS -> R.string.login_error_not_https
        ServerUrl.Problem.MALFORMED -> R.string.login_error_malformed
    }
    LoginError.NotNextcloud -> R.string.login_error_not_nextcloud
    is LoginError.Unreachable -> error.message()
}

/** The message for a failed request, shared by the screens. */
fun ServiceError.message(): Int = when (this) {
    ServiceError.Connectivity, ServiceError.Authentication -> R.string.error_unreachable
    is ServiceError.Server -> R.string.error_server
}
