package de.drehtuer.nextrss.domain

import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class ToolchainTest {
    @Test
    fun `JUnit 5 runs`() {
        assertEquals(21, Runtime.version().feature())
    }
}
