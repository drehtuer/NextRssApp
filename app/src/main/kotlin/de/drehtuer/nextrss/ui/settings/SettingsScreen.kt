package de.drehtuer.nextrss.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.ui.theme.SectionDivider
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ProgressRow
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SectionLabel
import de.drehtuer.nextrss.ui.theme.SettingsRow
import de.drehtuer.nextrss.ui.theme.SyncColors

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
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { NextRssTopBar(stringResource(R.string.settings_title), scroll, navigationIcon = { BackButton(onBack) }) },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            SectionLabel(stringResource(R.string.settings_account))
            state.serverUrl?.let { SettingsRow(stringResource(R.string.settings_server), value = it) }
            state.loginName?.let { SettingsRow(stringResource(R.string.settings_login_name), value = it) }
            LogoutRow(onLogout)
            SectionDivider()
            SectionLabel(stringResource(R.string.settings_about))
            SettingsRow(stringResource(R.string.settings_version), value = stringResource(R.string.settings_version_value, state.versionName, state.versionCode))
            SettingsRow(
                stringResource(R.string.settings_repository),
                Modifier.clickable { uriHandler.openUri(BuildConfig.REPOSITORY_URL) },
                value = BuildConfig.REPOSITORY_URL,
                trailing = R.drawable.ic_open_in_new,
            )
            SettingsRow(stringResource(R.string.settings_licenses), Modifier.clickable(onClick = onLicenses), value = stringResource(R.string.settings_license_notice))
        }
    }
    state.dialog?.let { LogoutDialogs(it, onConfirmLogout, onConfirmOfflineLogout, onDismissDialog) }
}

@Composable
private fun LogoutRow(onLogout: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    Row(
        Modifier.fillMaxWidth().height(56.dp).clickable(onClick = onLogout).padding(horizontal = ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_logout), contentDescription = null, tint = error)
        Text(stringResource(R.string.settings_logout), style = MaterialTheme.typography.bodyLarge, color = error)
    }
}

@Composable
private fun LogoutDialogs(dialog: LogoutDialog, onConfirm: () -> Unit, onConfirmOffline: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val message = MaterialTheme.typography.bodyLarge
    val destructive = ButtonDefaults.textButtonColors(contentColor = colors.error)
    val cancel = @Composable { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    when (dialog) {
        LogoutDialog.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            text = { Text(stringResource(R.string.settings_logout_confirm_message), style = message) },
            confirmButton = { TextButton(onClick = onConfirm, colors = destructive) { Text(stringResource(R.string.settings_logout_confirm)) } },
            dismissButton = cancel,
            containerColor = colors.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
        )
        LogoutDialog.Working -> AlertDialog(
            onDismissRequest = {},
            text = { ProgressRow(stringResource(R.string.settings_logging_out)) },
            confirmButton = {},
            containerColor = colors.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
        )
        is LogoutDialog.Offline -> AlertDialog(
            onDismissRequest = onDismiss,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.ic_cloud_off), contentDescription = null, tint = SyncColors.current.offline)
                        Text(stringResource(R.string.settings_logout_offline), style = message, color = colors.onSurface)
                    }
                    val detail = MaterialTheme.typography.bodyMedium
                    if (dialog.unsentReadMarks > 0) {
                        Text(
                            pluralStringResource(R.plurals.settings_logout_offline_unsent, dialog.unsentReadMarks, dialog.unsentReadMarks),
                            style = detail,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (dialog.passwordStillValid) Text(stringResource(R.string.settings_logout_offline_password), style = detail, color = colors.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = onConfirmOffline, colors = destructive) { Text(stringResource(R.string.settings_logout_anyway)) } },
            dismissButton = cancel,
            containerColor = colors.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
        )
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
    }
}
