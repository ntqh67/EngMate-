package com.engmate.app.feature.progress.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.Flow

/** A learning week, Monday to Sunday (ISO 8601). [id] such as "2026-W50" names it in Firestore. */
data class StudyWeek(val start: LocalDate, val end: LocalDate) {
    val id: String get() = "%d-W%02d".format(start.get(IsoFields.WEEK_BASED_YEAR), start.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
    /** e.g. "8/12 – 14/12". */
    val label: String get() = "${start.dayOfMonth}/${start.monthValue} – ${end.dayOfMonth}/${end.monthValue}"

    companion object {
        fun of(day: LocalDate): StudyWeek {
            val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return StudyWeek(monday, monday.plusDays(6))
        }
    }
}

data class LeaderboardEntry(val uid: String, val name: String, val xp: Long)

data class RankedEntry(val rank: Int, val entry: LeaderboardEntry, val isMe: Boolean)

/** What the screen shows: the top learners of the week and where the signed-in learner stands. */
data class LeaderboardData(val week: StudyWeek, val top: List<RankedEntry>, val me: RankedEntry?)

object LeaderboardRanking {
    const val TOP = 50

    /**
     * Highest XP first; equal XP share a rank (1, 2, 2, 4) and are listed by name. Learners with 0 XP are left out,
     * except the signed-in learner, who always gets a rank.
     */
    fun rank(entries: List<LeaderboardEntry>, myUid: String?): Pair<List<RankedEntry>, RankedEntry?> {
        val sorted = entries.distinctBy { it.uid }.filter { it.xp > 0 || it.uid == myUid }
            .sortedWith(compareByDescending<LeaderboardEntry> { it.xp }.thenBy { it.name.lowercase() }.thenBy { it.uid })
        var rank = 0
        var previous: Long? = null
        val ranked = sorted.mapIndexed { i, e ->
            if (e.xp != previous) { rank = i + 1; previous = e.xp }
            RankedEntry(rank, e, e.uid == myUid)
        }
        val me = ranked.firstOrNull { it.isMe }
        return ranked.filter { it.entry.xp > 0 }.take(TOP) to me
    }
}

/** Weekly XP leaderboard (SRS FR16, UC07). */
interface LeaderboardRepository {
    /** Publishes the learner's own weekly XP and emits the week's ranking; fails when the ranking cannot be read. */
    fun observe(uid: String): Flow<LeaderboardData>
}
