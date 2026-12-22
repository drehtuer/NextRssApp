package de.drehtuer.nextrss.domain.entry

import de.drehtuer.nextrss.domain.entry.ImmersiveEvent.LEAVE
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent.SCROLL
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent.TAP_CONTENT
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent.TOGGLE
import de.drehtuer.nextrss.domain.entry.ImmersiveState.HIDDEN
import de.drehtuer.nextrss.domain.entry.ImmersiveState.OFF
import de.drehtuer.nextrss.domain.entry.ImmersiveState.SHOWN
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/**
 * Every (state, event) pair of the immersive reading mode (design.md §8), the ignored ones included, and its start
 * state from the stored preference.
 */
class ImmersiveModeTest {
    /** The expected transition of every pair; `null` as preference means the stored preference is not changed. */
    private val expected: Map<Pair<ImmersiveState, ImmersiveEvent>, ImmersiveTransition> = mapOf(
        (OFF to TOGGLE) to ImmersiveTransition(HIDDEN, preference = true),
        (OFF to TAP_CONTENT) to ImmersiveTransition(OFF),
        (OFF to SCROLL) to ImmersiveTransition(OFF),
        (OFF to LEAVE) to ImmersiveTransition(OFF),
        (HIDDEN to TOGGLE) to ImmersiveTransition(OFF, preference = false),
        (HIDDEN to TAP_CONTENT) to ImmersiveTransition(SHOWN),
        (HIDDEN to SCROLL) to ImmersiveTransition(HIDDEN),
        (HIDDEN to LEAVE) to ImmersiveTransition(OFF),
        (SHOWN to TOGGLE) to ImmersiveTransition(OFF, preference = false),
        (SHOWN to TAP_CONTENT) to ImmersiveTransition(HIDDEN),
        (SHOWN to SCROLL) to ImmersiveTransition(HIDDEN),
        (SHOWN to LEAVE) to ImmersiveTransition(OFF),
    )

    @Test
    fun `the table covers all 12 pairs`() {
        assertEquals(ImmersiveState.entries.size * ImmersiveEvent.entries.size, expected.size)
        assertEquals(12, expected.size)
    }

    @TestFactory
    fun `every state and event`(): List<DynamicTest> = expected.map { (pair, transition) ->
        val (state, event) = pair
        DynamicTest.dynamicTest("$state + $event -> $transition") {
            assertEquals(transition, ImmersiveMode.transition(state, event))
        }
    }

    @Test
    fun `the entry view starts hidden when the preference is on, off otherwise (Remembered reading mode)`() {
        assertEquals(HIDDEN, ImmersiveMode.start(preference = true))
        assertEquals(OFF, ImmersiveMode.start(preference = false))
    }

    @Test
    fun `on hides the controls, a tap shows them, the next tap or scroll hides them (Show the controls)`() {
        var state = ImmersiveMode.start(preference = false)
        assertEquals(true, state.controlsVisible)
        state = ImmersiveMode.transition(state, TOGGLE).state
        assertEquals(false, state.controlsVisible)
        state = ImmersiveMode.transition(state, TAP_CONTENT).state
        assertEquals(true, state.controlsVisible)
        state = ImmersiveMode.transition(state, SCROLL).state
        assertEquals(false, state.controlsVisible)
    }

    @Test
    fun `immersive is on in Hidden and Shown, controls are visible in Off and Shown (Turn immersive mode off)`() {
        assertEquals(
            mapOf(OFF to false, HIDDEN to true, SHOWN to true),
            ImmersiveState.entries.associateWith {
                it.immersive
            },
        )
        assertEquals(
            mapOf(OFF to true, HIDDEN to false, SHOWN to true),
            ImmersiveState.entries.associateWith {
                it.controlsVisible
            },
        )
    }

    @Test
    fun `leaving restores the bars and keeps the preference for the next entry view (App restarted)`() {
        val left = ImmersiveMode.transition(HIDDEN, LEAVE)
        assertEquals(ImmersiveTransition(OFF, preference = null), left)
        assertEquals(HIDDEN, ImmersiveMode.start(preference = true))
    }
}
