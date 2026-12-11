package com.engmate.app.feature.quiz.data

import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.sync.ContentSync
import com.engmate.app.feature.quiz.domain.TopicQuestionPreparer
import com.engmate.app.feature.quiz.domain.TopicQuizBuilder
import javax.inject.Inject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stores the topic's built questions in Room through the local repository, so they are graded, kept in quiz history
 * and listed in the question bank like any other question. Writing locally (not to Firestore) keeps learners, who may
 * not edit shared content, from pushing anything. A topic that already has a full quiz is left as it is, so once
 * questions exist an admin's edits and deletions stand; otherwise only questions whose text is new are added.
 */
class RoomTopicQuestionPreparer @Inject constructor(
    private val topics: TopicLookup,
    private val questions: RoomQuestionRepository,
    private val content: ContentSync,
) : TopicQuestionPreparer {
    private val lock = Mutex()

    override suspend fun prepare(topicId: Long): Int = lock.withLock {
        // Questions an admin wrote for the topic come first; a failed fetch just means the local copy is used.
        try { content.loadTopic(topicId) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { }
        val current = questions.questionsForTopic(topicId)
        if (current.size >= TopicQuizBuilder.MIN_QUESTIONS) return@withLock 0
        val existing = current.map { it.content.trim().lowercase() }.toSet()
        TopicQuizBuilder.build(topicId, topics.wordsOf(topicId))
            .filter { it.content.trim().lowercase() !in existing }
            .onEach { questions.createLocal(it, localId(topicId, it.content)) }
            .size
    }

    companion object {
        /**
         * A stable negative id for a question built on this device. Shared (admin) questions keep Room's positive ids, so
         * the two never meet; the topic is part of the key, as the same wording may be built for two topics.
         */
        fun localId(topicId: Long, content: String): Long {
            val bytes = java.security.MessageDigest.getInstance("SHA-256").digest("topic-quiz:$topicId:${content.trim().lowercase()}".toByteArray())
            val value = bytes.take(8).fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) } and Long.MAX_VALUE
            return -(value.coerceAtLeast(1))
        }
    }
}
