package de.drehtuer.nextrss.domain.entry

/** The immersive reading mode of the entry view (entry-view "Immersive reading mode", design.md §8). */
enum class ImmersiveState {
    /** Not immersive: the app bar and the system bars are shown. */
    OFF,

    /** Immersive with the controls hidden: only the content is shown. */
    HIDDEN,

    /** Immersive with the controls shown after a tap, until the next tap or scroll. */
    SHOWN,
    ;

    /** Whether immersive mode is on, as the toggle shows it. */
    val immersive: Boolean get() = this != OFF

    /** Whether the app bar, its actions and the system bars are shown. */
    val controlsVisible: Boolean get() = this != HIDDEN
}

enum class ImmersiveEvent {
    /** The user turned immersive mode on or off. */
    TOGGLE,

    /** A tap on the content outside links and images, after they consumed their own taps. */
    TAP_CONTENT,

    /** The content was scrolled. */
    SCROLL,

    /** The entry view is left: the system bars are restored. */
    LEAVE,
}

/** The state after an event, and the [preference] to store (`settings.immersive`), or null to keep the stored one. */
data class ImmersiveTransition(val state: ImmersiveState, val preference: Boolean? = null)

/** The immersive mode as a pure state machine. Events a state does not handle leave it unchanged. */
object ImmersiveMode {
    /** The state an entry view starts in, from the stored preference (entry-view "Remembered reading mode"). */
    fun start(preference: Boolean): ImmersiveState = if (preference) ImmersiveState.HIDDEN else ImmersiveState.OFF

    fun transition(state: ImmersiveState, event: ImmersiveEvent): ImmersiveTransition = when (event) {
        ImmersiveEvent.TOGGLE ->
            if (state == ImmersiveState.OFF) {
                ImmersiveTransition(ImmersiveState.HIDDEN, preference = true)
            } else {
                ImmersiveTransition(ImmersiveState.OFF, preference = false)
            }
        ImmersiveEvent.TAP_CONTENT -> ImmersiveTransition(
            when (state) {
                ImmersiveState.OFF -> ImmersiveState.OFF
                ImmersiveState.HIDDEN -> ImmersiveState.SHOWN
                ImmersiveState.SHOWN -> ImmersiveState.HIDDEN
            },
        )
        ImmersiveEvent.SCROLL -> ImmersiveTransition(
            if (state ==
                ImmersiveState.SHOWN
            ) {
                ImmersiveState.HIDDEN
            } else {
                state
            },
        )
        // The preference stays on, so the next entry view starts hidden again.
        ImmersiveEvent.LEAVE -> ImmersiveTransition(ImmersiveState.OFF)
    }
}
