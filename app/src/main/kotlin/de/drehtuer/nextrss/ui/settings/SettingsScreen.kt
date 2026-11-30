package de.drehtuer.nextrss.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.ui.theme.ScreenPadding

/** Account, logout, version, repository and licenses (app-settings spec). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    onLogout: () -> Unit,
    onConfirmLogout: () -> Unit,
    onConfirmOfflineLogout: () -> Unit,
    onDismissDialog: () -> Unit,
    onLicenses: () -> Unit,
    onBack: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())) {
            Section(R.string.settings_account)
            state.serverUrl?.let { ListItem(headlineContent = { Text(it) }, overlineContent = { Text(stringResource(R.string.settings_server)) }) }
            state.loginName?.let { ListItem(headlineContent = { Text(it) }, overlineContent = { Text(stringResource(R.string.settings_login_name)) }) }
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_logout), color = MaterialTheme.colorScheme.error) },
                modifier = Modifier.clickable(onClick = onLogout),
            )
            HorizontalDivider()
            Section(R.string.settings_about)
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_version_value, state.versionName, state.versionCode)) },
                overlineContent = { Text(stringResource(R.string.settings_version)) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_repository)) },
                supportingContent = { Text(BuildConfig.REPOSITORY_URL) },
                modifier = Modifier.clickable { uriHandler.openUri(BuildConfig.REPOSITORY_URL) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_licenses)) },
                supportingContent = { Text(stringResource(R.string.settings_license_notice)) },
                modifier = Modifier.clickable(onClick = onLicenses),
            )
        }
    }
    state.dialog?.let { LogoutDialogs(it, onConfirmLogout, onConfirmOfflineLogout, onDismissDialog) }
}

@Composable
private fun LogoutDialogs(dialog: LogoutDialog, onConfirm: () -> Unit, onConfirmOffline: () -> Unit, onDismiss: () -> Unit) {
    when (dialog) {
        LogoutDialog.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            text = { Text(stringResource(R.string.settings_logout_confirm_message)) },
            confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.settings_logout_confirm)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
        LogoutDialog.Working -> AlertDialog(
            onDismissRequest = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.settings_logging_out))
                }
            },
            confirmButton = {},
        )
        is LogoutDialog.Offline -> AlertDialog(
            onDismissRequest = onDismiss,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_logout_offline))
                    if (dialog.unsentReadMarks > 0) {
                        Text(pluralStringResource(R.plurals.settings_logout_offline_unsent, dialog.unsentReadMarks, dialog.unsentReadMarks))
                    }
                    if (dialog.passwordStillValid) Text(stringResource(R.string.settings_logout_offline_password))
                }
            },
            confirmButton = { TextButton(onClick = onConfirmOffline) { Text(stringResource(R.string.settings_logout_anyway)) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Section(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
    }
}
