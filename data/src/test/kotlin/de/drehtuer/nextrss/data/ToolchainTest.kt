package de.drehtuer.nextrss.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.domain.Fixtures
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ToolchainTest {
    @Test
    fun `Robolectric provides a context`() {
        assertNotNull(ApplicationProvider.getApplicationContext<Context>())
    }

    @Test
    fun `domain test fixtures are on the test classpath`() {
        assertEquals("https://cloud.example.org", Fixtures.SERVER_URL)
    }
}
