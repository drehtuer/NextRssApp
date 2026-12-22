package de.drehtuer.nextrss

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** The attributes of every element named [tag] in the XML resource [id]. */
    private fun attributesOf(id: Int, tag: String): List<Map<String, String>> {
        val parser = context.resources.getXml(id)
        val found = mutableListOf<Map<String, String>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == tag) {
                found += (0 until parser.attributeCount).associate { parser.getAttributeName(it) to parser.getAttributeValue(it) }
            }
        }
        return found
    }

    @Test
    fun `backup is disabled so the app password never leaves the device`() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `data extraction rules exclude everything from cloud backup and device transfer`() {
        val excluded = attributesOf(R.xml.data_extraction_rules, "exclude").map { it["domain"] }
        // Five domains, once for cloud backup and once for device transfer.
        assertEquals(listOf("root", "file", "database", "sharedpref", "external").let { it + it }, excluded)
    }

    @Test
    fun `network security config forbids cleartext and trusts only system CAs`() {
        val baseConfig = attributesOf(R.xml.network_security_config, "base-config").single()
        assertEquals("false", baseConfig["cleartextTrafficPermitted"])
        assertEquals(listOf("system"), attributesOf(R.xml.network_security_config, "certificates").map { it["src"] })
    }

    @Test
    fun `the app requests network access`() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertContains(info.requestedPermissions.orEmpty().toList(), android.Manifest.permission.INTERNET)
    }

    @Test
    fun `the app draws its own top bars, the theme adds no action bar`() {
        val activity = org.robolectric.Robolectric.buildActivity(de.drehtuer.nextrss.ui.MainActivity::class.java).setup().get()
        kotlin.test.assertNull(activity.actionBar)
    }

    @Test
    fun `the launcher icon is the adaptive icon, round and themed (handoff Launcher icon)`() {
        val info = context.applicationInfo
        assertEquals(R.mipmap.ic_launcher, info.icon)
        val layers = attributesOf(R.mipmap.ic_launcher, "background") + attributesOf(R.mipmap.ic_launcher, "foreground") +
            attributesOf(R.mipmap.ic_launcher, "monochrome")
        assertEquals(
            listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground, R.drawable.ic_launcher_monochrome)
                .map { "@$it" },
            layers.map { it["drawable"] },
        )
    }

    @Test
    fun `placing or reconfiguring a widget opens its configuration (home-widget Choosing the widget's list)`() {
        val provider = attributesOf(R.xml.widget_info, "appwidget-provider").single()
        assertEquals("de.drehtuer.nextrss.widget.WidgetConfigActivity", provider["configure"])
        val configure = android.content.Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setPackage(context.packageName)
        val activities = context.packageManager.queryIntentActivities(configure, 0).map { it.activityInfo }
        assertEquals(listOf("de.drehtuer.nextrss.widget.WidgetConfigActivity"), activities.map { it.name })
        kotlin.test.assertTrue(activities.single().exported)
    }

    @Test
    fun `a placed widget can be reconfigured from the launcher (home-widget Changing the widget's list)`() {
        val features = attributesOf(R.xml.widget_info, "appwidget-provider").single()["widgetFeatures"]
        // The flag "reconfigurable" is 0x1, whichever way the resource parser renders it.
        kotlin.test.assertContains(listOf("reconfigurable", "0x1", "1"), features)
    }
}
