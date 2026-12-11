package com.engmate.app.feature.quiz.presentation.topics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.quiz.domain.AttemptSummary
import com.engmate.app.feature.quiz.domain.QuizAttemptRepository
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

/** Học → Quiz: the vocabulary topics a quiz can be taken on (UC16 step 1). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TopicQuizzesViewModel @Inject constructor(topics: TopicLookup, session: UserSession, attempts: QuizAttemptRepository) : ViewModel() {
    private val best: Flow<Map<Long, Int>> = session.user.flatMapLatest { user ->
        if (user == null) flowOf(emptyMap()) else attempts.observeHistory(user.uid).map(::bestPercentByTopic).catch { emit(emptyMap()) }
    }

    val state: StateFlow<TopicQuizzesUiState> = combine(topics.observeTopics(), best) { list, best ->
        TopicQuizzesUiState(loading = false, topics = list.filter { it.wordCount > 0 }, bestPercent = best)
    }.catch { emit(TopicQuizzesUiState(loading = false, failed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TopicQuizzesUiState())
}
