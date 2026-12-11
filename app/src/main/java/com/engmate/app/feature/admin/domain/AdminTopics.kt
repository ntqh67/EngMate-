package com.engmate.app.feature.admin.domain

import com.engmate.app.core.contracts.TopicRef
import kotlinx.coroutines.flow.Flow

/** What an admin types for a vocabulary topic (UC08). [level] is a CEFR level; it is stored in the topic's description. */
data class TopicInput(val title: String = "", val level: String = "", val category: String = "") {
    fun normalized() = copy(title = title.trim().replace(SPACES, " "), level = level.trim().uppercase(), category = category.trim())
    private companion object { val SPACES = Regex("\\s+") }
}

enum class TopicField { TITLE, LEVEL }

object TopicValidator {
    val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    const val TITLE_INVALID = "Tên chủ đề cần 2–50 ký tự"
    const val TITLE_TAKEN = "Chủ đề đã tồn tại"
    const val LEVEL_INVALID = "Chọn trình độ A1–C2"

    fun errors(input: TopicInput): Map<TopicField, String> = buildMap {
        val value = input.normalized()
        if (value.title.length !in 2..50) put(TopicField.TITLE, TITLE_INVALID)
        if (value.level !in levels) put(TopicField.LEVEL, LEVEL_INVALID)
    }
}

class InvalidTopic(val errors: Map<TopicField, String>) : IllegalArgumentException("Chủ đề không hợp lệ")
class TopicMissing : IllegalStateException("Chủ đề không còn tồn tại")
class TopicInUse : IllegalStateException("Chủ đề đã có người làm quiz nên không xoá được. Hãy sửa tên hoặc xoá từng câu hỏi chưa ai làm.")

/** Admin management of vocabulary topics. Words of a deleted topic stay in the dictionary without a topic. */
interface AdminTopicRepository {
    fun observeTopics(): Flow<List<TopicRef>>
    suspend fun get(id: Long): TopicInput?
    /** Throws [InvalidTopic]. */
    suspend fun create(input: TopicInput): Long
    /** Throws [InvalidTopic] or [TopicMissing]. */
    suspend fun update(id: Long, input: TopicInput)
    /** Deletes the topic and its quiz questions. Throws [TopicInUse] when a question is in someone's quiz history, or [TopicMissing]. */
    suspend fun delete(id: Long)
}
