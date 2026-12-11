package com.engmate.app.feature.admin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.datastore.RetiredTopicTitles
import com.engmate.app.core.database.EngMateDatabase
import com.engmate.app.feature.admin.data.RoomAdminTopicRepository
import com.engmate.app.feature.admin.domain.*
import com.engmate.app.feature.admin.presentation.AdminUiState
import com.engmate.app.feature.admin.presentation.QuestionEditor
import com.engmate.app.feature.quiz.data.RoomQuestionRepository
import com.engmate.app.feature.quiz.data.VocabularyTopicLookup
import com.engmate.app.feature.quiz.domain.*
import com.engmate.app.feature.vocabulary.data.RoomWordRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Admin content management (SRS FR14, UC08, UC20). */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class AdminTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = Clock.fixed(Instant.ofEpochMilli(1), ZoneOffset.UTC)
    private lateinit var db: EngMateDatabase
    private lateinit var retired: RetiredTopicTitles
    private lateinit var topics: RoomAdminTopicRepository
    private lateinit var questions: RoomQuestionRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, EngMateDatabase::class.java).allowMainThreadQueries().build()
        retired = RetiredTopicTitles(context)
        questions = RoomQuestionRepository(db.questions(), clock)
        topics = RoomAdminTopicRepository(db, db.vocabulary(), db.questions(), VocabularyTopicLookup(RoomWordRepository(db.vocabulary(), clock)), retired)
    }

    @After fun tearDown() = db.close()

    @Test fun topicInputIsValidatedAndTitlesAreUnique() = runBlocking {
        assertEquals(setOf(TopicField.TITLE, TopicField.LEVEL), TopicValidator.errors(TopicInput("x", "Z9")).keys)
        val id = topics.create(TopicInput("  Du   lịch ", "a2", "Đời sống"))
        assertEquals(TopicInput("Du lịch", "A2", "Đời sống"), topics.get(id))
        val taken = runCatching { topics.create(TopicInput("du lịch", "B1")) }.exceptionOrNull() as InvalidTopic
        assertEquals(TopicValidator.TITLE_TAKEN, taken.errors[TopicField.TITLE])
        // Saving a topic under its own title is fine.
        topics.update(id, TopicInput("Du lịch", "B1"))
        assertEquals("B1", topics.get(id)?.level)
    }

    @Test fun renamingOrDeletingRetiresTheOldTitleSoTheSeederSkipsIt() = runBlocking {
        val id = topics.create(TopicInput("Thể thao", "A1"))
        topics.update(id, TopicInput("Thể thao & sức khoẻ", "A1"))
        assertTrue(retired.contains("thể thao"))
        assertFalse(retired.contains("Thể thao & sức khoẻ"))
        topics.delete(id)
        assertTrue(retired.contains("Thể thao & sức khoẻ"))
        assertNull(topics.get(id))
        assertTrue(runCatching { topics.delete(id) }.exceptionOrNull() is TopicMissing)
    }

    @Test fun deletingATopicRemovesItsQuestions() = runBlocking {
        val id = topics.create(TopicInput("Màu sắc", "A1"))
        val q = questions.create(QuestionInput(topicId = id, content = "“red” nghĩa là gì?",
            options = listOf("đỏ", "xanh", "vàng", "tím").mapIndexed { i, o -> OptionInput(o, i == 0) }))
        topics.delete(id)
        assertNull(db.questions().get(q))
    }

    @Test fun questionEditorBuildsTheRightInput() {
        val mc = QuestionEditor(category = QuestionCategory.VOCABULARY, topicId = 3, lessonId = 9, content = "Q",
            options = listOf("a", "b", "c", "d"), correctIndex = 2)
        val input = mc.toInput()
        assertEquals(3L, input.topicId); assertNull(input.lessonId); assertFalse(input.isPlacement)
        assertEquals(listOf(false, false, true, false), input.options.map { it.isCorrect })
        assertTrue(QuestionValidator.errors(input).isEmpty())

        val fill = mc.copy(category = QuestionCategory.GRAMMAR, answerType = AnswerType.FILL_BLANK, options = listOf("goes", " ", "go"))
        val fillInput = fill.toInput()
        assertNull(fillInput.topicId); assertEquals(9L, fillInput.lessonId)
        assertEquals(listOf(OptionInput("goes", true), OptionInput("go", true)), fillInput.options)

        val placement = mc.copy(category = QuestionCategory.PLACEMENT).toInput()
        assertTrue(placement.isPlacement); assertNull(placement.topicId); assertNull(placement.lessonId)
    }

    @Test fun editorRoundTripsAStoredQuestion() {
        val q = Question(5, 3, null, false, AnswerType.MULTIPLE_CHOICE, "Q", null,
            listOf("a", "b", "c", "d").mapIndexed { i, o -> QuestionOption(i.toLong(), o, i == 1, i) }, null)
        val editor = QuestionEditor.of(q)
        assertEquals(5L, editor.id); assertEquals(1, editor.correctIndex); assertEquals(QuestionCategory.VOCABULARY, editor.category)
        assertEquals(listOf("a", "b", "c", "d"), editor.toInput().options.map { it.content })
    }

    @Test fun questionListFiltersByCategoryAndSearch() {
        fun q(id: Long, topic: Long?, lesson: Long?, text: String) = Question(id, topic, lesson, false, AnswerType.FILL_BLANK, text, null,
            listOf(QuestionOption(id, "x", true, 0)), null)
        val state = AdminUiState(topics = listOf(TopicRef(1, "Gia đình")), questions = listOf(q(1, 1, null, "mother"), q(2, null, 4, "He ___")),
            category = QuestionCategory.VOCABULARY)
        assertEquals(listOf(1L), state.visibleQuestions.map { it.id })
        assertEquals(listOf(1L), state.copy(query = "gia").visibleQuestions.map { it.id })
        assertTrue(state.copy(query = "zzz").visibleQuestions.isEmpty())
        assertEquals(listOf(2L), state.copy(category = QuestionCategory.GRAMMAR).visibleQuestions.map { it.id })
        assertEquals(1, state.questionCount(1))
    }
}
