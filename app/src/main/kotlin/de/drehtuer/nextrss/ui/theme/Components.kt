package de.drehtuer.nextrss.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import de.drehtuer.nextrss.R

/*
 * The components the screens share, styled as the design handoff's "Components" table specifies.
 */

/**
 * [topBarHeight] high with a title of one line, [surface][androidx.compose.material3.ColorScheme.surface]; switches to
 * surfaceContainer when content scrolls under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextRssTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    TopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        expandedHeight = topBarHeight(),
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.surface,
            scrolledContainerColor = colors.surfaceContainer,
            titleContentColor = colors.onSurface,
            navigationIconContentColor = colors.onSurfaceVariant,
            actionIconContentColor = colors.onSurfaceVariant,
        ),
    )
}

object BannerTags {
    const val OFFLINE = "banner-offline"
    const val ERROR = "banner-error"
    const val INFO = "banner-info"
}

/** The look of a [Banner]: the server not reached, an error, or a neutral note. */
enum class BannerStyle { OFFLINE, ERROR, INFO }

/**
 * A rounded banner below the top bar: icon, the [text] and an optional [action] button at the end of the row. The side
 * margin is the caller's: [ScreenPadding] under a top bar, none inside a padded column.
 */
@Composable
fun Banner(style: BannerStyle, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val sync = SyncColors.current
    val colors = MaterialTheme.colorScheme
    data class Look(
        val background: Color,
        @param:DrawableRes val icon: Int,
        val iconTint: Color,
        val text: Color,
        val tag: String,
    )
    val look = when (style) {
        BannerStyle.OFFLINE -> Look(
            sync.offlineContainer,
            R.drawable.ic_cloud_off,
            sync.offline,
            colors.onSurface,
            BannerTags.OFFLINE,
        )
        BannerStyle.ERROR -> Look(
            sync.errorContainer,
            R.drawable.ic_sync_problem,
            sync.errorIcon,
            sync.onErrorContainer,
            BannerTags.ERROR,
        )
        BannerStyle.INFO -> Look(
            colors.surfaceContainer,
            R.drawable.ic_info,
            colors.onSurfaceVariant,
            colors.onSurface,
            BannerTags.INFO,
        )
    }
    Surface(
        color = look.background,
        contentColor = look.text,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().testTag(look.tag),
    ) {
        // With an action the row keeps its 48 dp button inside: less padding around it, as in the handoff's mock-up.
        val padding = if (action ==
            null
        ) {
            PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        } else {
            PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        }
        Row(
            Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(look.icon), contentDescription = null, tint = look.iconTint)
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            action?.invoke()
        }
    }
}

/** A 24 dp indicator followed by its [text]. */
@Composable
fun ProgressRow(text: String, modifier: Modifier = Modifier, indicatorModifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator(
            modifier = indicatorModifier.size(24.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer,
            strokeWidth = 3.dp,
        )
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The label above a group of settings rows. */
@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
    )
}

/** The divider between list rows, inset on the left. */
@Composable
fun InsetDivider() {
    HorizontalDivider(
        Modifier.padding(start = ScreenPadding),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** The divider between settings sections, inset on both sides. */
@Composable
fun SectionDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** A settings row: [headline] with an optional [value] below it and an optional [trailing] icon. */
@Composable
fun SettingsRow(
    headline: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    @DrawableRes trailing: Int? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = ScreenPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(headline, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            value?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.let {
            Icon(painterResource(it), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The height of [NextRssTopBar] below the status bar: 64 dp, or more when its title needs it. */
@Composable
fun topBarHeight(): Dp {
    val title = MaterialTheme.typography.titleLarge
    // Text keeps the ratio of line height to font size when the system scales large fonts less than small ones.
    val line = with(LocalDensity.current) { title.fontSize.toDp() } * (title.lineHeight.value / title.fontSize.value)
    return max(TopBarMinHeight, line + TopBarTextPadding * 2)
}

private val TopBarMinHeight = 64.dp

/** The least space above and below the title. */
private val TopBarTextPadding = 8.dp
