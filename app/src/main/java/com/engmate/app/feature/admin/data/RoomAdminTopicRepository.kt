package com.engmate.app.feature.admin.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.database.EngMateDatabase
import com.engmate.app.core.datastore.RetiredTopicTitles
import com.engmate.app.feature.admin.domain.*
import com.engmate.app.feature.quiz.data.local.QuestionDao
import com.engmate.app.feature.vocabulary.data.local.TopicEntity
import com.engmate.app.feature.vocabulary.data.local.VocabularyDao
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Topics live in the vocabulary tables; the level goes in `description`, as the vocabulary seeder stores it. */
class RoomAdminTopicRepository @Inject constructor(
    private val database: EngMateDatabase,
    private val topics: VocabularyDao,
    private val questions: QuestionDao,
    private val lookup: TopicLookup,
    private val retired: RetiredTopicTitles,
) : AdminTopicRepository {
    override fun observeTopics(): Flow<List<TopicRef>> = lookup.observeTopics()

    override suspend fun get(id: Long): TopicInput? =
        topics.getTopic(id)?.let { TopicInput(it.title, it.description.orEmpty(), it.category.orEmpty()) }

    private suspend fun validate(input: TopicInput, id: Long?): TopicInput {
        val value = input.normalized()
        val errors = TopicValidator.errors(value).toMutableMap()
        val same = lookup.observeTopics().first().firstOrNull { it.title.equals(value.title, ignoreCase = true) }
        if (same != null && same.id != id) errors.putIfAbsent(TopicField.TITLE, TopicValidator.TITLE_TAKEN)
        if (errors.isNotEmpty()) throw InvalidTopic(errors)
        return value
    }

    override suspend fun create(input: TopicInput): Long {
        val value = validate(input, null)
        retired.remove(value.title)
        return topics.insertTopic(TopicEntity(title = value.title, description = value.level, category = value.category.ifEmpty { null }))
    }

    override suspend fun update(id: Long, input: TopicInput) {
        val value = validate(input, id)
        val current = topics.getTopic(id) ?: throw TopicMissing()
        topics.updateTopic(current.copy(title = value.title, description = value.level, category = value.category.ifEmpty { null }))
        if (!current.title.equals(value.title, ignoreCase = true)) { retired.add(current.title); retired.remove(value.title) }
    }

    override suspend fun delete(id: Long) {
        val topic = topics.getTopic(id) ?: throw TopicMissing()
        try {
            database.withTransaction {
                val own = questions.forTopic(id)
                if (own.any { questions.isAnswered(it.question.id) }) throw TopicInUse()
                own.forEach { questions.delete(it.question.id) }
                if (topics.deleteTopic(id) == 0) throw TopicMissing()
            }
        } catch (_: SQLiteConstraintException) {
            // Quiz history rows still point at the topic.
            throw TopicInUse()
        }
        retired.add(topic.title)
    }

    /** Ids of the topic's questions, for removing them from the shared store too. */
    suspend fun questionIds(id: Long): List<Long> = questions.forTopic(id).map { it.question.id }
}
