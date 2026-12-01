package de.drehtuer.nextrss.ui.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.ui.theme.SectionDivider
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import de.drehtuer.nextrss.ui.theme.SectionLabel
import de.drehtuer.nextrss.ui.theme.SettingsRow

object LicensesTags {
    const val LIST = "licenses-list"
}

/** A library distributed with the app and where its license text is. */
data class ThirdPartyLicense(val name: String, val license: String, val licenseUrl: String)

/** The license information (app-settings "License information"); the third-party list is maintained by hand. */
object Licenses {
    private const val APACHE_2 = "Apache License 2.0"
    private const val APACHE_2_URL = "https://www.apache.org/licenses/LICENSE-2.0"

    /** Every library in the release APK; update it when a dependency is added (design.md §2). */
    val THIRD_PARTY = listOf(
        ThirdPartyLicense("AndroidX (Activity, Compose, Core, DataStore, Glance, Lifecycle, Navigation, Room, Startup, WorkManager)", APACHE_2, APACHE_2_URL),
        ThirdPartyLicense("Coil", APACHE_2, "https://github.com/coil-kt/coil/blob/main/LICENSE.txt"),
        ThirdPartyLicense("jsoup", "MIT License", "https://jsoup.org/license"),
        ThirdPartyLicense("Kotlin standard library, kotlinx.coroutines, kotlinx.serialization", APACHE_2, APACHE_2_URL),
        ThirdPartyLicense("Material Symbols", APACHE_2, "https://github.com/google/material-design-icons/blob/master/LICENSE"),
        ThirdPartyLicense("OkHttp, Okio", APACHE_2, "https://square.github.io/okhttp/#license"),
        ThirdPartyLicense("Retrofit", APACHE_2, "https://square.github.io/retrofit/#license"),
    )

    /** The GPLv3 text, the repository's LICENSE file copied into the assets at build time. */
    fun gplText(context: Context): String = context.assets.open("LICENSE").bufferedReader().use { it.readText() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(gplText: String, onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val paragraphs = gplText.split(Regex("""\n\s*\n"""))
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val secondary = MaterialTheme.typography.bodyMedium
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { NextRssTopBar(stringResource(R.string.settings_licenses), scroll, navigationIcon = { BackButton(onBack) }) },
    ) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets).testTag(LicensesTags.LIST), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Text(
                    stringResource(R.string.licenses_notice),
                    style = secondary,
                    color = secondaryColor,
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
                )
            }
            item { SectionLabel(stringResource(R.string.licenses_third_party)) }
            items(Licenses.THIRD_PARTY) { library ->
                SettingsRow(library.name, Modifier.clickable { uriHandler.openUri(library.licenseUrl) }, value = library.license)
            }
            item { SectionDivider() }
            item { SectionLabel(stringResource(R.string.licenses_gpl)) }
            items(paragraphs) {
                Text(it.trim(), style = secondary, color = secondaryColor, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
            }
        }
    }
}
