package io.github.lecheeel.tortoise.data.settings

object VolumeShortcutAction {
    const val SOLVE = "solve"
    const val QUICK_SOLVE = "quick_solve"
    const val REFILL = "refill"
    const val REPLAY_HAPTIC = "replay_haptic"
    const val REFILL_AND_REPLAY_HAPTIC = "refill_and_replay_haptic"
    const val CLEAR_INPUT = "clear_input"
    const val NONE = "none"

    val ALL = listOf(SOLVE, QUICK_SOLVE, CLEAR_INPUT, REFILL, REPLAY_HAPTIC, REFILL_AND_REPLAY_HAPTIC, NONE)

    fun normalize(action: String): String {
        return if (action in ALL) action else NONE
    }
}
