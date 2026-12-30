package com.omniroute.android.loop

/**
 * The words a turn says when it stops before it is finished, and the one seam that keeps them out of the budget.
 *
 * `TurnBudget` knows *why* a turn stopped - out of time, out of rounds, too many failures in a row - and it is the only
 * thing that knows it. It does not know how to say it, and it should not: a sentence inside a pure class is a sentence no
 * translator can see, and fetching one from resources would drag a `Context` into a class whose whole value is that it is
 * tested without a phone.
 *
 * So the reason is the budget's, the words are the screen's, and this is where they meet. The default is English, which is
 * what the loop says when nobody supplied anything (a test, or a host that has not been given a context); the app passes
 * one that reads the strings.
 */
fun interface StopText {

    /**
     * The sentence for a stopped turn.
     *
     * [limit] is the cap that was reached, [mistakes] how many failed steps in a row, and [mistake] what the last one
     * failed at. **The number belongs in the sentence**: somebody deciding whether to send "continue" is asking how close
     * they are, and "too many steps" answers a different question from "after 20 steps".
     */
    fun text(reason: TurnBudget.StopReason, limit: Int, mistakes: Int, mistake: MistakeReason?): String
}

/** What the loop says when no host supplied words: the sentences it has always said. */
object EnglishStopText : StopText {
    override fun text(reason: TurnBudget.StopReason, limit: Int, mistakes: Int, mistake: MistakeReason?): String =
        when (reason) {
        TurnBudget.StopReason.OUT_OF_TIME ->
            "Stopped: this reply ran out of time. Send \"continue\" and I will pick up where I stopped."
        TurnBudget.StopReason.OUT_OF_ROUNDS ->
            "Stopped after $limit steps in one reply. Send \"continue\" and I will pick up where I stopped."
        TurnBudget.StopReason.FAILURE_STREAK ->
            "Stopped after $mistakes failed steps in a row" +
                (mistake?.let { ": ${it.label}" } ?: "") +
                ". Nothing else was tried, so nothing was spent. Send \"continue\" to try a different approach."
    }
}
