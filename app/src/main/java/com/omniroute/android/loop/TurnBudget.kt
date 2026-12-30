package com.omniroute.android.loop

/**
 * Why a round failed. The set is Cline's (`apps/cli/src/runtime/interactive/mistakes.ts`), which counts a mistake
 * per round and stops after three in a row. A failed request, a call whose arguments did not parse, and a tool that
 * threw are three different things to tell a person about, so they are three values and not one "error" string.
 */
enum class MistakeReason(val label: String) {
    API_ERROR("the provider request failed"),
    INVALID_TOOL_CALL("the model asked for a call that could not be run as written"),
    TOOL_EXECUTION_FAILED("a tool failed while running")
}

/**
 * What one turn is allowed to spend, and the sentence it says when it runs out.
 *
 * The loop used to stop on a bare round count with one fixed sentence, which is both too small for
 * "search, read, search, read, answer" and unable to say *which* budget ran out. Three separate budgets, as Cline
 * keeps them: rounds, consecutive failures, and a wall clock. Each one speaks for itself.
 *
 * **Nothing here knows how the turn is connected.** The budget is the same for a hosted provider, a local model and
 * a CLI relayed over a pipe: the round cap is about the model going in circles, not about the transport, and a
 * branch on connection kind here would be the first place the two paths drift apart.
 *
 * Pure on purpose: every method is arithmetic over counters, so the whole thing is testable without a phone, a
 * provider or a tool.
 */
class TurnBudget(
    val maxRounds: Int = DEFAULT_MAX_ROUNDS,
    /** How the stop is said: the reason is this class's, the words are the host's (see StopText). */
    private val stopText: StopText = EnglishStopText,
    val maxConsecutiveMistakes: Int = DEFAULT_MAX_CONSECUTIVE_MISTAKES,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val deadlineAt: Long = Long.MAX_VALUE
) {

    var rounds = 0
        private set

    var consecutiveMistakes = 0
        private set

    /** True when the turn may start another round; false means [roundLimitNote] is the reason to show. */
    fun beginRound(): Boolean {
        if (rounds >= maxRounds) return false
        if (clock() >= deadlineAt) return false
        rounds++
        return true
    }

    /** The clock ran out rather than the rounds. Only meaningful after a false [beginRound]. */
    fun outOfTime(): Boolean = clock() >= deadlineAt

    /** A round that produced a usable reply. Any failure streak is over. */
    fun noteSuccess() {
        consecutiveMistakes = 0
    }

    /**
     * A round that failed for [reason]. Returns the sentence to stop the turn with, or null to keep going.
     *
     * The shape is Cline's resolver minus the question: in a chat there is nobody to ask mid-turn, and the next
     * message is the person's answer.
     */
    fun noteMistake(reason: MistakeReason): String? {
        consecutiveMistakes++
        if (consecutiveMistakes < maxConsecutiveMistakes) return null
        return mistakeNote(reason)
    }

    /** Why the turn may not start another round, or null when it may. */
    fun stopReason(): StopReason? = when {
        outOfTime() -> StopReason.OUT_OF_TIME
        rounds >= maxRounds -> StopReason.OUT_OF_ROUNDS
        else -> null
    }

    /** The sentence for a turn that used its rounds or its clock. */
    fun roundLimitNote(): String = stopText.text(stopReason() ?: StopReason.OUT_OF_ROUNDS, maxRounds, consecutiveMistakes, null)

    /** The sentence for a turn stopped on a failure streak, naming what failed. */
    fun mistakeNote(reason: MistakeReason): String =
        stopText.text(StopReason.FAILURE_STREAK, maxRounds, consecutiveMistakes, reason)

    /** Why a turn stopped before it was finished. The words are [StopText]'s. */
    enum class StopReason { OUT_OF_TIME, OUT_OF_ROUNDS, FAILURE_STREAK }

    companion object {
        /**
         * Cline's step cap is the run's, not the reply's, and its CLI leaves the model room for a real
         * search-read-answer loop. Four was ours and it cut honest work short.
         */
        const val DEFAULT_MAX_ROUNDS = 20

        /** Cline's `CLI_DEFAULT_MAX_CONSECUTIVE_MISTAKES` (`apps/cli/src/runtime/defaults.ts`). */
        const val DEFAULT_MAX_CONSECUTIVE_MISTAKES = 3
    }
}
