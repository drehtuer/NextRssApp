package de.drehtuer.nextrss.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ProgressRow
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SectionDivider
import de.drehtuer.nextrss.ui.theme.SectionLabel
import de.drehtuer.nextrss.ui.theme.SettingsRow
import de.drehtuer.nextrss.ui.theme.SyncColors

/**
 * Account, logout, text sizes, row spacing, version, repository and licenses (app-settings spec). [onAppTextSize] and
 * [onWidgetTextSize] ask for one step from the current size, `UiTextSize::larger` or `smaller`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    onAppTextSize: ((UiTextSize) -> UiTextSize?) -> Unit,
    onWidgetTextSize: ((UiTextSize) -> UiTextSize?) -> Unit,
    onCompactList: (Boolean) -> Unit,
    onCompactWidget: (Boolean) -> Unit,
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
        topBar = {
            NextRssTopBar(stringResource(R.string.settings_title), scroll, navigationIcon = { BackButton(onBack) })
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            SectionLabel(stringResource(R.string.settings_account))
            state.serverUrl?.let { SettingsRow(stringResource(R.string.settings_server), value = it) }
            state.loginName?.let { SettingsRow(stringResource(R.string.settings_login_name), value = it) }
            LogoutRow(onLogout)
            SectionDivider()
            TextSizes(state, onAppTextSize, onWidgetTextSize)
            SectionDivider()
            SectionLabel(stringResource(R.string.settings_row_spacing))
            SwitchRow(R.string.settings_compact_list, state.compactList, onCompactList)
            SwitchRow(R.string.settings_compact_widget, state.compactWidget, onCompactWidget)
            SectionDivider()
            SectionLabel(stringResource(R.string.settings_about))
            SettingsRow(
                stringResource(R.string.settings_version),
                value = stringResource(R.string.settings_version_value, state.versionName, state.versionCode),
            )
            SettingsRow(
                stringResource(R.string.settings_repository),
                Modifier.clickable { uriHandler.openUri(BuildConfig.REPOSITORY_URL) },
                value = BuildConfig.REPOSITORY_URL,
                trailing = R.drawable.ic_open_in_new,
            )
            SettingsRow(
                stringResource(R.string.settings_licenses),
                Modifier.clickable(onClick = onLicenses),
                value = stringResource(R.string.settings_license_notice),
            )
        }
    }
    state.dialog?.let { LogoutDialogs(it, onConfirmLogout, onConfirmOfflineLogout, onDismissDialog) }
}

@Composable
private fun LogoutRow(onLogout: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onLogout)
            .padding(horizontal = ScreenPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_logout), contentDescription = null, tint = error)
        Text(stringResource(R.string.settings_logout), style = MaterialTheme.typography.bodyLarge, color = error)
    }
}

/** The section with the text sizes of the app and the widget. */
@Composable
private fun TextSizes(
    state: SettingsState,
    onApp: ((UiTextSize) -> UiTextSize?) -> Unit,
    onWidget: ((UiTextSize) -> UiTextSize?) -> Unit,
) {
    SectionLabel(stringResource(R.string.settings_text_size))
    TextSizeRow(
        R.string.settings_text_size_app,
        state.appTextSize,
        smaller = R.string.settings_text_size_app_smaller,
        larger = R.string.settings_text_size_app_larger,
        onStep = onApp,
    )
    TextSizeRow(
        R.string.settings_text_size_widget,
        state.widgetTextSize,
        smaller = R.string.settings_text_size_widget_smaller,
        larger = R.string.settings_text_size_widget_larger,
        onStep = onWidget,
    )
}

/** A setting that is on or off; the whole row switches it. */
@Composable
private fun SwitchRow(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = ScreenPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked, onCheckedChange = null)
    }
}

/**
 * A text size setting: its [label], and its [size] in percent between the buttons for the next [smaller] and [larger]
 * size. A button without a next size is disabled. Screen readers announce a new size.
 */
@Composable
private fun TextSizeRow(
    @StringRes label: Int,
    size: UiTextSize,
    @StringRes smaller: Int,
    @StringRes larger: Int,
    onStep: ((UiTextSize) -> UiTextSize?) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = ScreenPadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        IconButton({ onStep(UiTextSize::smaller) }, Modifier.size(48.dp), enabled = size.smaller() != null) {
            Icon(painterResource(R.drawable.ic_remove), contentDescription = stringResource(smaller))
        }
        Text(
            stringResource(R.string.settings_text_size_percent, size.percent),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 56.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        IconButton({ onStep(UiTextSize::larger) }, Modifier.size(48.dp), enabled = size.larger() != null) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(larger))
        }
    }
}

@Composable
private fun LogoutDialogs(
    dialog: LogoutDialog,
    onConfirm: () -> Unit,
    onConfirmOffline: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val message = MaterialTheme.typography.bodyLarge
    val destructive = ButtonDefaults.textButtonColors(contentColor = colors.error)
    val cancel = @Composable { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    when (dialog) {
        LogoutDialog.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            text = {
                Text(
                    stringResource(R.string.settings_logout_confirm_message),
                    style = message,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirm, colors = destructive) {
                    Text(stringResource(R.string.settings_logout_confirm))
                }
            },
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
            text = { OfflineLogoutText(dialog) },
            confirmButton = {
                TextButton(onClick = onConfirmOffline, colors = destructive) {
                    Text(stringResource(R.string.settings_logout_anyway))
                }
            },
            dismissButton = cancel,
            containerColor = colors.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
        )
    }
}

/** What a logout without the server loses and leaves behind; it scrolls when it does not fit. */
@Composable
private fun OfflineLogoutText(dialog: LogoutDialog.Offline) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_cloud_off),
                contentDescription = null,
                tint = SyncColors.current.offline,
            )
            Text(
                stringResource(R.string.settings_logout_offline),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
            )
        }
        val detail = MaterialTheme.typography.bodyMedium
        dialog.unsentChanges.takeIf { it > 0 }?.let { unsent ->
            Text(
                pluralStringResource(R.plurals.settings_logout_offline_unsent, unsent, unsent),
                style = detail,
                color = colors.onSurfaceVariant,
            )
        }
        if (dialog.passwordStillValid) {
            Text(
                stringResource(R.string.settings_logout_offline_password),
                style = detail,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
    }
}
