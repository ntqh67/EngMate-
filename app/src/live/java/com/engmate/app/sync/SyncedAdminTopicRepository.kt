package com.engmate.app.sync

import com.engmate.app.feature.admin.data.RoomAdminTopicRepository
import com.engmate.app.feature.admin.domain.AdminTopicRepository
import com.engmate.app.feature.admin.domain.TopicInput
import com.engmate.app.feature.vocabulary.data.local.VocabularyDao
import java.time.Clock
import javax.inject.Inject

/** Admin topic edits: saved in Room with the same rules, then pushed to Firestore so learners' devices get them. */
class SyncedAdminTopicRepository @Inject constructor(
    private val local: RoomAdminTopicRepository,
    private val dao: VocabularyDao,
    private val remote: FirestoreContent,
    private val clock: Clock,
) : AdminTopicRepository by local {
    override suspend fun create(input: TopicInput): Long = local.create(input).also { push(it) }

    override suspend fun update(id: Long, input: TopicInput) {
        local.update(id, input)
        push(id)
    }

    override suspend fun delete(id: Long) {
        val questionIds = local.questionIds(id)
        local.delete(id)
        remote.deleteTopic(id, questionIds, clock.millis())
    }

    private suspend fun push(id: Long) = dao.getTopic(id)?.let { remote.putTopic(it, clock.millis()) }
}
