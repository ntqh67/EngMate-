package com.engmate.app.feature.progress

import com.engmate.app.feature.progress.domain.*
import com.engmate.app.feature.progress.presentation.LeaderboardUiState
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

/** Weekly XP leaderboard (SRS FR16). */
class LeaderboardTest {
    @Test fun weekRunsMondayToSundayWithAnIsoId() {
        val week = StudyWeek.of(LocalDate.of(2026, 12, 11)) // a Friday
        assertEquals(LocalDate.of(2026, 12, 7), week.start)
        assertEquals(LocalDate.of(2026, 12, 13), week.end)
        assertEquals("2026-W50", week.id)
        assertEquals("7/12 – 13/12", week.label)
        assertEquals(week, StudyWeek.of(LocalDate.of(2026, 12, 7)))
        assertEquals(week, StudyWeek.of(LocalDate.of(2026, 12, 13)))
        // The ISO week-based year differs from the calendar year around New Year.
        assertEquals("2026-W53", StudyWeek.of(LocalDate.of(2027, 1, 1)).id)
    }

    @Test fun equalXpSharesARankAndZeroXpIsHidden() {
        val entries = listOf(LeaderboardEntry("a", "An", 120), LeaderboardEntry("b", "Bình", 90), LeaderboardEntry("c", "Chi", 90),
            LeaderboardEntry("d", "Dũng", 40), LeaderboardEntry("e", "Em", 0))
        val (top, me) = LeaderboardRanking.rank(entries, "c")
        assertEquals(listOf(1, 2, 2, 4), top.map { it.rank })
        assertEquals(listOf("a", "b", "c", "d"), top.map { it.entry.uid })
        assertEquals(2, me?.rank); assertTrue(me!!.isMe)
    }

    @Test fun theLearnerAlwaysGetsARankEvenWithoutXp() {
        val (top, me) = LeaderboardRanking.rank(listOf(LeaderboardEntry("a", "An", 10), LeaderboardEntry("me", "Tôi", 0)), "me")
        assertEquals(listOf("a"), top.map { it.entry.uid })
        assertEquals(2, me?.rank)
        // Without XP this week there is no rank to show yet.
        assertNull(LeaderboardUiState(data = LeaderboardData(StudyWeek.of(LocalDate.of(2026, 12, 11)), top, me)).myRankLabel)
        val (_, ranked) = LeaderboardRanking.rank(listOf(LeaderboardEntry("a", "An", 10), LeaderboardEntry("me", "Tôi", 5)), "me")
        assertEquals("Hạng 2", LeaderboardUiState(data = LeaderboardData(StudyWeek.of(LocalDate.of(2026, 12, 11)), top, ranked)).myRankLabel)
    }

    @Test fun listIsCappedAndALowRankReadsAsOutsideTheTop() {
        val others = (1..60).map { LeaderboardEntry("u$it", "Người $it", 1000L - it) }
        val (top, me) = LeaderboardRanking.rank(others + LeaderboardEntry("me", "Tôi", 1), "me")
        assertEquals(LeaderboardRanking.TOP, top.size)
        assertEquals(61, me?.rank)
        val state = LeaderboardUiState(data = LeaderboardData(StudyWeek.of(LocalDate.of(2026, 12, 11)), top, me))
        assertEquals("Ngoài top 50", state.myRankLabel)
    }
}
