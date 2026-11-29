package de.drehtuer.nextrss.nextcloud

import de.drehtuer.nextrss.domain.Fixtures
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class ToolchainTest {
    @Test
    fun `JUnit 5 runs`() {
        assertEquals(21, Runtime.version().feature())
    }

    @Test
    fun `domain test fixtures are on the test classpath`() {
        assertEquals("https://cloud.example.org", Fixtures.SERVER_URL)
    }
}
