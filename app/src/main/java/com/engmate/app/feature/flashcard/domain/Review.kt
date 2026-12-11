package com.engmate.app.feature.flashcard.domain

import com.engmate.app.core.database.WordLearningStatus
import kotlin.math.max
import kotlin.math.floor
import kotlinx.coroutines.flow.Flow

data class ReviewState(
    val repetition: Int = 0,
    val intervalDays: Int = 1,
    val easeFactor: Double = Sm2.START_EASE,
    val lastReviewedAt: Long? = null,
    val nextReviewAt: Long = 0,
    val status: WordLearningStatus = WordLearningStatus.NEW,
)

/** The four flashcard answers and their SM-2 quality. Rất khó means the card was forgotten. */
enum class Grade(val quality: Int, val label: String) {
    VERY_HARD(1, "Rất khó"), HARD(3, "Khó"), MEDIUM(4, "Vừa"), EASY(5, "Dễ");
    val remembered get() = quality >= Sm2.REMEMBERED
}

/**
 * Spaced repetition (F04), same rule as Khang's BlackBerry flashcard app (the Obsidian Spaced Repetition plugin's maths).
 * [quality] 0–5: below 3 = Rất khó, 3 = Khó, 4 = Vừa, 5 = Dễ.
 * Rất khó: ease -0.2, back in 1 day, starts over. Khó: ease -0.2, interval x 0.5.
 * Vừa: interval x ease. Dễ: ease +0.2, interval x ease x 1.3. Ease never goes below 1.3.
 */
object Sm2 {
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    /** Lowest quality that counts as remembered; below it the card starts over. */
    const val REMEMBERED = 3
    /** Quality from which a word counts as mastered. */
    const val KNOWN = 4
    /** New words added to the study count each day. */
    const val NEW_PER_DAY = 20
    private const val MAX_DAYS = 36525
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    fun review(state: ReviewState, quality: Int, now: Long): ReviewState {
        require(quality in 0..5) { "quality must be 0–5" }
        val base = max(1, state.intervalDays)
        val ease = when {
            quality < KNOWN -> max(MIN_EASE, state.easeFactor - 0.2)   // Rất khó, Khó
            quality == KNOWN -> state.easeFactor                       // Vừa
            else -> state.easeFactor + 0.2                             // Dễ
        }
        val next = when {
            quality < REMEMBERED -> 1.0
            quality < KNOWN -> base * 0.5
            quality == KNOWN -> base * ease
            else -> base * ease * 1.3
        }
        val repetition = if (quality < REMEMBERED) 0 else state.repetition + 1
        val interval = floor(next + 0.5).toInt().coerceIn(1, MAX_DAYS)
        return ReviewState(repetition, interval, ease, now, now + interval * DAY_MS,
            if (quality >= KNOWN) WordLearningStatus.MASTERED else WordLearningStatus.LEARNING)
    }
}

/** When a card comes back, for the grade buttons: "6 ngày", "1,5 tháng", "1,1 năm". */
fun intervalLabel(days: Int): String {
    fun tenths(per: Int) = ((days * 10 + per / 2) / per).let { "${it / 10}" + if (it % 10 == 0) "" else ",${it % 10}" }
    return when {
        days < 30 -> "$days ngày"
        days < 365 -> "${tenths(30)} tháng"
        else -> "${tenths(365)} năm"
    }
}

interface ReviewRepository {
    fun observe(uid: String, word: String): Flow<ReviewState?>
    /** Words to study now: due reviews plus up to [Sm2.NEW_PER_DAY] never-reviewed handbook words. */
    fun observeDueCount(uid: String): Flow<Int>
    suspend fun dueWords(uid: String, limit: Int = 50): List<String>
    /** Applies one SM-2 review and returns the new state. Throws [com.engmate.app.feature.vocabulary.domain.WordMissing]. */
    suspend fun review(uid: String, word: String, quality: Int): ReviewState
}
