package com.engmate.app.feature.flashcard

import com.engmate.app.core.database.WordLearningStatus
import com.engmate.app.feature.flashcard.domain.Grade
import com.engmate.app.feature.flashcard.domain.ReviewState
import com.engmate.app.feature.flashcard.domain.Sm2
import com.engmate.app.feature.flashcard.domain.intervalLabel
import org.junit.Assert.*
import org.junit.Test

class Sm2Test {
    private val day = 24 * 60 * 60 * 1000L

    @Test fun knownCardsGetLongerIntervals() {
        var state = ReviewState()
        val intervals = (1..4).map { state = Sm2.review(state, Sm2.KNOWN, now = it * day); state.intervalDays }
        assertEquals(listOf(3, 8, 20, 50), intervals) // interval x 2.5, as in the BlackBerry app
        assertEquals(WordLearningStatus.MASTERED, state.status)
        assertEquals(4 * day + 50 * day, state.nextReviewAt)
        assertEquals(2.5, state.easeFactor, 1e-9) // Vừa keeps the ease factor
    }

    @Test fun forgettingRestartsAndLowersEase() {
        val learned = Sm2.review(Sm2.review(ReviewState(), 5, 0), 5, 0)
        val forgot = Sm2.review(learned, Grade.VERY_HARD.quality, now = 10 * day)
        assertEquals(0, forgot.repetition)
        assertEquals(1, forgot.intervalDays)
        assertEquals(11 * day, forgot.nextReviewAt)
        assertEquals(WordLearningStatus.LEARNING, forgot.status)
        assertTrue(forgot.easeFactor < learned.easeFactor)
    }

    @Test fun easeNeverDropsBelowMinimum() {
        var state = ReviewState()
        repeat(20) { state = Sm2.review(state, 0, 0) }
        assertEquals(Sm2.MIN_EASE, state.easeFactor, 1e-9)
    }

    @Test fun easierGradesSpaceTheCardFurther() {
        // Three reviews in a row with the same grade, then compare the third interval and the ease.
        fun after(g: Grade) = (1..3).fold(ReviewState()) { s, i -> Sm2.review(s, g.quality, i * day) }
        val hard = after(Grade.HARD); val medium = after(Grade.MEDIUM); val easy = after(Grade.EASY)
        assertTrue(hard.intervalDays < medium.intervalDays && medium.intervalDays < easy.intervalDays)
        assertTrue(hard.easeFactor < medium.easeFactor && medium.easeFactor < easy.easeFactor)
        assertEquals(0, after(Grade.VERY_HARD).repetition) // Rất khó always starts over
        assertEquals(listOf(false, true, true, true), Grade.entries.map { it.remembered })
        // A new card: Rất khó 1, Khó 1, Vừa 3, Dễ 4 days, as on the BlackBerry buttons.
        assertEquals(listOf(1, 1, 3, 4), Grade.entries.map { Sm2.review(ReviewState(), it.quality, 0).intervalDays })
        assertEquals(listOf(1, 20, 60), listOf(hard, medium, easy).map { it.intervalDays }) // third review: 1; 3→8→20; 4→15→60
    }

    @Test fun intervalLabelsReadLikeTheBlackBerryApp() {
        assertEquals(listOf("1 ngày", "29 ngày", "1 tháng", "1,5 tháng", "1 năm", "1,1 năm"),
            listOf(1, 29, 30, 45, 365, 400).map(::intervalLabel))
    }

    @Test(expected = IllegalArgumentException::class) fun qualityOutOfRangeIsRejected() { Sm2.review(ReviewState(), 6, 0) }
}
