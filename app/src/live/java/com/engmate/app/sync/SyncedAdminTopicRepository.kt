package com.engmate.app.sync

import com.engmate.app.feature.admin.data.RoomAdminTopicRepository
import com.engmate.app.feature.admin.domain.AdminTopicRepository
import com.engmate.app.feature.admin.domain.TopicInput
import com.engmate.app.feature.vocabulary.data.local.VocabularyDao
import java.time.Clock
import javax.inject.Inject

/**
 * Admin topic edits: saved in Room with the same rules, then pushed to Firestore so learners' devices get them.
 *
 * Known limit: the Room id is the shared id (topics/{id}), as for grammar lessons and questions. That is safe with one
 * admin device at a time, since learners never create topics; two admins creating topics on different devices at once
 * could get the same id, and the later one would win.
 */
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
