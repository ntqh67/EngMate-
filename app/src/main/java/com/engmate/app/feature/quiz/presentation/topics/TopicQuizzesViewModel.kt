package com.engmate.app.feature.quiz.presentation.topics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.quiz.domain.AttemptSummary
import com.engmate.app.feature.quiz.domain.Question
import com.engmate.app.feature.quiz.domain.QuestionCategory
import com.engmate.app.feature.quiz.domain.QuestionRepository
import com.engmate.app.feature.quiz.domain.QuizAttemptRepository
import com.engmate.app.feature.quiz.presentation.quiz.QuizViewModel.Companion.QUIZ_SIZE
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

data class TopicQuizzesUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val topics: List<TopicRef> = emptyList(),
    /** Best quiz score per topic in percent; empty for guests. */
    val bestPercent: Map<Long, Int> = emptyMap(),
    /** Quiz questions stored per topic, for topics an admin filled with questions but no words. */
    val questionCount: Map<Long, Int> = emptyMap(),
) {
    /** Topics with at least one quiz attempt. */
    val doneCount: Int get() = topics.count { it.id in bestPercent }
    /** Topics grouped by level in CEFR order; topics without a level come last under "Khác". */
    val groups: List<Pair<String, List<TopicRef>>> get() = topics.groupBy { it.level ?: OTHER }
        .toList().sortedBy { (level, _) -> if (level == OTHER) "Z" else level }

    companion object { const val OTHER = "Khác" }
}

/** Best score in percent per vocabulary topic over [attempts]. */
internal fun bestPercentByTopic(attempts: List<AttemptSummary>): Map<Long, Int> = attempts
    .filter { it.topicId != null && it.totalQuestions > 0 }
    .groupBy { it.topicId!! }
    .mapValues { (_, list) -> list.maxOf { Math.round(it.correctCount * 100f / it.totalQuestions) } }

/** Vocabulary questions per topic. */
internal fun questionCountByTopic(questions: List<Question>): Map<Long, Int> =
    questions.filter { it.category == QuestionCategory.VOCABULARY }.groupingBy { it.topicId!! }.eachCount()

/**
 * Topics a quiz can be taken on: those with words (the quiz is built from them) and those an admin gave at least a full
 * quiz of questions without words.
 */
internal fun quizTopics(topics: List<TopicRef>, questionCount: Map<Long, Int>): List<TopicRef> =
    topics.filter { it.wordCount > 0 || (questionCount[it.id] ?: 0) >= QUIZ_SIZE }

/** Học → Quiz: the vocabulary topics a quiz can be taken on (UC16 step 1). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TopicQuizzesViewModel @Inject constructor(topics: TopicLookup, session: UserSession, attempts: QuizAttemptRepository,
                                                questions: QuestionRepository) : ViewModel() {
    private val best: Flow<Map<Long, Int>> = session.user.flatMapLatest { user ->
        if (user == null) flowOf(emptyMap()) else attempts.observeHistory(user.uid).map(::bestPercentByTopic).catch { emit(emptyMap()) }
    }

    private val counts: Flow<Map<Long, Int>> = questions.observeQuestions().map(::questionCountByTopic).catch { emit(emptyMap()) }

    val state: StateFlow<TopicQuizzesUiState> = combine(topics.observeTopics(), best, counts) { list, best, counts ->
        TopicQuizzesUiState(loading = false, topics = quizTopics(list, counts), bestPercent = best, questionCount = counts)
    }.catch { emit(TopicQuizzesUiState(loading = false, failed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TopicQuizzesUiState())
}
