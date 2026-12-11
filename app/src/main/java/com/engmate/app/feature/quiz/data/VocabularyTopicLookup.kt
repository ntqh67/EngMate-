package com.engmate.app.feature.quiz.data

import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.contracts.TopicWordRef
import com.engmate.app.feature.vocabulary.domain.WordRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Reads vocabulary topics through the vocabulary feature's public [WordRepository]; it never writes vocabulary data. */
class VocabularyTopicLookup @Inject constructor(private val words: WordRepository) : TopicLookup {
    override fun observeTopics(): Flow<List<TopicRef>> = words.observeTopics().map { topics ->
        // The vocabulary seeder stores the topic's CEFR level in its description.
        topics.map { TopicRef(it.id, it.title, it.description?.takeIf { d -> d.matches(LEVEL) }, it.wordCount) }
    }

    override suspend fun titleOf(topicId: Long): String? = words.observeTopics().first().firstOrNull { it.id == topicId }?.title

    override suspend fun wordsOf(topicId: Long): List<TopicWordRef> = words.observeTopicWords(topicId).first().mapNotNull { w ->
        w.meaningVi?.trim()?.takeIf { it.isNotEmpty() }?.let { TopicWordRef(w.word, it, w.partOfSpeech) }
    }

    private companion object { val LEVEL = Regex("[ABC][12]") }
}
