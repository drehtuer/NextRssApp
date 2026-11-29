package de.drehtuer.nextrss

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class BuildConfigTest {
    @Test
    fun `version name and code are set`() {
        assertTrue(BuildConfig.VERSION_NAME.matches(Regex("""\d+\.\d+\.\d+.*""")))
        assertTrue(BuildConfig.VERSION_CODE >= 1)
    }

    @Test
    fun `repository URL points at the GitHub repository`() {
        assertEquals("https://github.com/drehtuer/NextRssApp", BuildConfig.REPOSITORY_URL)
    }
}
