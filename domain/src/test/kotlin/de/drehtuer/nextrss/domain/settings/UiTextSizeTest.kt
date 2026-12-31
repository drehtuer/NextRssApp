package de.drehtuer.nextrss.domain.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** app-settings "Text size steps". */
class UiTextSizeTest {
    @Test
    fun `the steps are 85, 100, 115, 130 and 150 percent`() {
        assertEquals(listOf(85, 100, 115, 130, 150), UiTextSize.entries.map { it.percent })
        assertEquals(listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f), UiTextSize.entries.map { it.factor })
    }

    @Test
    fun `larger goes to the next step and ends at 150 percent (Next step, Limits)`() {
        assertEquals(
            mapOf(
                UiTextSize.P85 to UiTextSize.P100,
                UiTextSize.P100 to UiTextSize.P115,
                UiTextSize.P115 to UiTextSize.P130,
                UiTextSize.P130 to UiTextSize.P150,
                UiTextSize.P150 to null,
            ),
            UiTextSize.entries.associateWith { it.larger() },
        )
    }

    @Test
    fun `smaller goes to the step before and ends at 85 percent (Limits)`() {
        assertEquals(
            mapOf(
                UiTextSize.P85 to null,
                UiTextSize.P100 to UiTextSize.P85,
                UiTextSize.P115 to UiTextSize.P100,
                UiTextSize.P130 to UiTextSize.P115,
                UiTextSize.P150 to UiTextSize.P130,
            ),
            UiTextSize.entries.associateWith { it.smaller() },
        )
    }
}
