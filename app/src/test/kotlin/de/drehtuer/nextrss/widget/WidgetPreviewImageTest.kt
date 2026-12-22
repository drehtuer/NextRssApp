package de.drehtuer.nextrss.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser

/**
 * The widget picker's static preview image (home-widget spec, handoff "Picker preview").
 *
 * The Pixel Launcher renders `previewLayout`; launchers such as Nova Launcher show only `previewImage`. The image is
 * `widget_preview.xml` drawn by these tests, so both previews show the same thing. Run with `-PwriteWidgetPreview` to
 * redraw the checked-in PNGs instead of comparing against them, see `doc/android.adoc`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPreviewImageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `the widget declares both the preview layout and the preview image`() {
        val parser = context.resources.getXml(R.xml.widget_info)
        var attributes = emptyMap<String, String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "appwidget-provider") {
                attributes = (0 until parser.attributeCount).associate {
                    parser.getAttributeName(it) to parser.getAttributeValue(it)
                }
            }
        }
        assertEquals("@${R.layout.widget_preview}", attributes["previewLayout"])
        assertEquals("@${R.drawable.widget_preview_image}", attributes["previewImage"])
    }

    @Test
    @Config(qualifiers = "en-rUS-xxhdpi")
    fun `the light preview image matches the preview layout`() = checkImage("drawable-nodpi")

    @Test
    @Config(qualifiers = "en-rUS-night-xxhdpi")
    fun `the dark preview image matches the preview layout`() = checkImage("drawable-night-nodpi")

    /** Draws the preview layout and writes it to [folder], or compares it with the image the resources resolve to. */
    private fun checkImage(folder: String) {
        val rendered = render()
        val resDir = System.getProperty(RES_DIR_PROPERTY)
        if (resDir != null) {
            val file = java.io.File(resDir, "$folder/$FILE_NAME")
            file.parentFile?.mkdirs()
            file.outputStream().use { rendered.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return
        }
        val unscaled = BitmapFactory.Options().apply { inScaled = false }
        val stored = BitmapFactory.decodeResource(context.resources, R.drawable.widget_preview_image, unscaled)
        assertEquals("size of $folder/$FILE_NAME", rendered.width to rendered.height, stored.width to stored.height)
        val differing = differingPixels(rendered, stored)
        assertTrue(
            "$folder/$FILE_NAME differs from widget_preview.xml in $differing pixels; redraw it with " +
                "./gradlew :app:testDebugUnitTest --tests '*WidgetPreviewImageTest' -PwriteWidgetPreview",
            differing <= rendered.width * rendered.height * MAX_DIFFERING_SHARE,
        )
    }

    /** The preview layout at the widget's default size of 3 × 3 cells, in the current qualifiers' density and theme. */
    private fun render(): Bitmap {
        val size = Math.round(SIZE_DP * context.resources.displayMetrics.density)
        val view = LayoutInflater.from(context).inflate(R.layout.widget_preview, FrameLayout(context), false)
        val spec = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        view.measure(spec, spec)
        view.layout(0, 0, size, size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    /** How many pixels of [a] and [b] differ by more than [CHANNEL_TOLERANCE] in any channel. */
    private fun differingPixels(a: Bitmap, b: Bitmap): Int {
        val first = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val second = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        fun channel(pixel: Int, shift: Int) = pixel ushr shift and 0xFF
        return first.indices.count { i ->
            CHANNEL_SHIFTS.any { Math.abs(channel(first[i], it) - channel(second[i], it)) > CHANNEL_TOLERANCE }
        }
    }

    private companion object {
        const val RES_DIR_PROPERTY = "nextrss.widgetPreview.resDir"
        const val FILE_NAME = "widget_preview_image.png"

        /** About the size of 3 × 3 cells on the Pixel 10a; launchers scale the image into their preview box. */
        const val SIZE_DP = 250

        /** Anti-aliasing may differ slightly between Robolectric versions; a changed string or colour does not pass. */
        const val CHANNEL_TOLERANCE = 8
        const val MAX_DIFFERING_SHARE = 0.0001
        val CHANNEL_SHIFTS = listOf(0, 8, 16, 24)
    }
}
