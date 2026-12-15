package com.aksharlens.data.progress

/** Small summaries of practice time (no streak pressure: days this week, not "don't break it"). */
object PracticeStats {
    /** Days with any practice in the 7 days ending today. */
    fun daysThisWeek(days: Map<Long, Long>, nowMs: Long): Int {
        val today = nowMs / SkillRules.DAY_MS
        return days.count { (d, ms) -> ms > 0 && d in (today - 6)..today }
    }

    /** Minutes practised in the 7 days ending today (rounded, at least 1 if any). */
    fun minutesThisWeek(days: Map<Long, Long>, nowMs: Long): Int {
        val today = nowMs / SkillRules.DAY_MS
        val ms = days.filterKeys { it in (today - 6)..today }.values.sum()
        return if (ms <= 0) 0 else maxOf(1, Math.round(ms / 60_000.0).toInt())
    }
}
