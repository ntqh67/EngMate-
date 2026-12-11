package com.engmate.app.core.contracts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** [level] is the CEFR level the topic is written for, when known. */
data class TopicRef(val id: Long, val title: String, val level: String? = null, val wordCount: Int = 0)

/** A topic word as the quiz needs it: the English word and its Vietnamese meaning. */
data class TopicWordRef(val word: String, val meaningVi: String, val partOfSpeech: String? = null)

/**
 * Vocabulary topics for the quiz module (topic quizzes, question bank, history titles).
 * Bound in di/IntegrationContractsModule.
 */
interface TopicLookup {
    /** Must emit at least once (an empty list is fine). */
    fun observeTopics(): Flow<List<TopicRef>>
    suspend fun titleOf(topicId: Long): String?
    /** Words of the topic that have a Vietnamese meaning; the topic quiz is built from them. */
    suspend fun wordsOf(topicId: Long): List<TopicWordRef> = emptyList()
}

/** No topics, so screens fall back to the numeric topic id. Used by tests. */
class EmptyTopicLookup : TopicLookup {
    override fun observeTopics(): Flow<List<TopicRef>> = flowOf(emptyList())
    override suspend fun titleOf(topicId: Long): String? = null
}
