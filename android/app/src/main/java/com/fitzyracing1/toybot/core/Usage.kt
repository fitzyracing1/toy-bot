package com.fitzyracing1.toybot.core

/** Daily time limit logic (pure, so it can be tested). limitMinutes == 0 means no limit. */
object Usage {
    fun remainingSeconds(limitMinutes: Int, usedSeconds: Long): Long =
        if (limitMinutes <= 0) Long.MAX_VALUE else maxOf(0L, limitMinutes * 60L - usedSeconds)

    fun isOver(limitMinutes: Int, usedSeconds: Long) = remainingSeconds(limitMinutes, usedSeconds) == 0L

    /** Topic log line kept on the device only: time, activity title and a short, already filtered snippet. */
    fun topicLine(time: String, seedTitle: String, filteredChildText: String): String =
        "$time  $seedTitle: " + filteredChildText.replace(Regex("\\s+"), " ").take(60)
}
