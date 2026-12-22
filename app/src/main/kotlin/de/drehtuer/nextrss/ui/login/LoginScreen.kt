package de.drehtuer.nextrss.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import de.drehtuer.nextrss.ui.theme.Banner
import de.drehtuer.nextrss.ui.theme.BannerStyle
import de.drehtuer.nextrss.ui.theme.ProgressRow
import de.drehtuer.nextrss.ui.theme.ScreenPadding

object LoginTags {
    const val URL_FIELD = "login-url"
    const val PROGRESS = "login-progress"
}

/**
 * The login (nextcloud-auth spec): one layout per [LoginState]; every user action is a [LoginEvent]. No top bar; the
 * state's content sits below the title and its buttons at the bottom of the screen.
 */
@Composable
fun LoginScreen(state: LoginState, onEvent: (LoginEvent) -> Unit) {
    Scaffold { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = ScreenPadding, end = ScreenPadding, top = 48.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Text(stringResource(R.string.login_title), style = MaterialTheme.typography.headlineSmall)
                when (state) {
                    is LoginState.EnteringUrl -> EnteringUrl(state, onEvent)
                    is LoginState.Initiating -> Progress(R.string.login_connecting)
                    is LoginState.WaitingForBrowser -> WaitingForBrowser(state, onEvent)
                    is LoginState.Polling -> Progress(R.string.login_checking)
                    is LoginState.Expired -> {
                        Notice(
                            R.drawable.ic_timer_off,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            R.string.login_expired,
                        )
                        Buttons { FilledButton(R.string.login_start_again) { onEvent(LoginEvent.StartOver) } }
                    }
                    is LoginState.LoggedIn -> Progress(R.string.login_logged_in)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EnteringUrl(state: LoginState.EnteringUrl, onEvent: (LoginEvent) -> Unit) {
    OutlinedTextField(
        value = state.input,
        onValueChange = { onEvent(LoginEvent.UrlChanged(it)) },
        label = { Text(stringResource(R.string.login_url_label)) },
        placeholder = { Text(stringResource(R.string.login_url_hint)) },
        // Only HTTPS is supported, so the scheme is not typed (nextcloud-auth "Fixed HTTPS prefix").
        prefix = { Text(stringResource(R.string.login_url_prefix)) },
        singleLine = true,
        isError = state.error != null,
        supportingText = state.error?.let { error -> { FieldError(error.message()) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Go,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onGo = { onEvent(LoginEvent.Submit) }),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag(LoginTags.URL_FIELD),
    )
    Buttons { FilledButton(R.string.login_connect) { onEvent(LoginEvent.Submit) } }
}

@Composable
private fun FieldError(text: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ColumnScope.WaitingForBrowser(state: LoginState.WaitingForBrowser, onEvent: (LoginEvent) -> Unit) {
    Notice(
        R.drawable.ic_open_in_browser,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
        R.string.login_waiting,
    )
    if (state.notFinished || state.error != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.notFinished) Banner(BannerStyle.INFO, stringResource(R.string.login_not_finished))
            state.error?.let { Banner(it.bannerStyle(), stringResource(it.message())) }
        }
    }
    Buttons {
        FilledButton(R.string.login_check_again) { onEvent(LoginEvent.CheckAgain) }
        OutlinedButton(
            onClick = { onEvent(LoginEvent.ReopenBrowser) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(stringResource(R.string.login_reopen_browser))
        }
        TextButton(onClick = { onEvent(LoginEvent.StartOver) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(stringResource(R.string.login_start_over))
        }
    }
}

/** A 64 dp circle with [icon] above the state's [message]. */
@Composable
private fun Notice(icon: Int, circle: Color, iconTint: Color, message: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(64.dp).background(circle, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(40.dp))
        }
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The state's buttons, full width at the bottom of the screen. */
@Composable
private fun ColumnScope.Buttons(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.weight(1f))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun FilledButton(text: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(text)) }
}

@Composable
private fun Progress(text: Int) {
    ProgressRow(stringResource(text), indicatorModifier = Modifier.testTag(LoginTags.PROGRESS))
}

/** The server not reached looks offline; an answer with an error looks like an error. */
private fun ServiceError.bannerStyle(): BannerStyle =
    if (this is ServiceError.Server) BannerStyle.ERROR else BannerStyle.OFFLINE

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
