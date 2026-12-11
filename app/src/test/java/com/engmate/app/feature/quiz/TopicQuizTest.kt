package com.engmate.app.feature.quiz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.engmate.app.core.contracts.TopicLookup
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.contracts.TopicWordRef
import com.engmate.app.core.database.EngMateDatabase
import com.engmate.app.feature.quiz.data.RoomQuestionRepository
import com.engmate.app.feature.quiz.data.RoomTopicQuestionPreparer
import com.engmate.app.feature.quiz.domain.*
import com.engmate.app.feature.quiz.presentation.topics.TopicQuizzesUiState
import com.engmate.app.feature.quiz.presentation.topics.bestPercentByTopic
import com.engmate.app.feature.quiz.presentation.topics.questionCountByTopic
import com.engmate.app.feature.quiz.presentation.topics.quizTopics
import com.engmate.app.feature.vocabulary.data.local.TopicEntity
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Vocabulary topic quizzes (SRS FR09, UC16). */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class TopicQuizTest {
    private val family = listOf(
        TopicWordRef("mother", "mẹ", "noun"), TopicWordRef("father", "bố, cha", "noun"), TopicWordRef("sister", "chị, em gái"),
        TopicWordRef("brother", "anh, em trai"), TopicWordRef("uncle", "chú, bác"), TopicWordRef("aunt", "cô, dì"),
    )

    @Test fun eachWordGivesTwoValidQuestionsWithOneRightAnswer() {
        val built = TopicQuizBuilder.build(7, family)
        assertEquals(family.size * 2, built.size)
        built.forEach { q ->
            assertTrue(QuestionValidator.errors(q).isEmpty())
            assertEquals(7L, q.topicId); assertEquals(4, q.options.size); assertEquals(1, q.options.count { it.isCorrect })
        }
        val mother = built.first { it.content == TopicQuizBuilder.meaningQuestion("mother") }
        assertEquals("mẹ", mother.options.single { it.isCorrect }.content)
        assertEquals("“mother” (noun) nghĩa là “mẹ”.", mother.explanation)
        val reverse = built.first { it.content == TopicQuizBuilder.wordQuestion("mẹ") }
        assertEquals("mother", reverse.options.single { it.isCorrect }.content)
    }

    @Test fun buildingIsRepeatableAndTheRightAnswerMovesAround() {
        assertEquals(TopicQuizBuilder.build(7, family), TopicQuizBuilder.build(7, family))
        val positions = TopicQuizBuilder.build(7, family).map { q -> q.options.indexOfFirst { it.isCorrect } }.toSet()
        assertTrue("right answer is not always in the same place", positions.size > 1)
    }

    @Test fun duplicatesBlanksAndTinyTopicsAreHandled() {
        val messy = family + TopicWordRef("Mother", "mẹ ruột") + TopicWordRef("mum", "mẹ") + TopicWordRef(" ", "trống") + TopicWordRef("x", " ")
        val built = TopicQuizBuilder.build(7, messy)
        assertEquals("one question pair per distinct word and meaning", family.size * 2, built.size)
        assertTrue("four options need at least four words", TopicQuizBuilder.build(7, family.take(3)).isEmpty())
        assertEquals(8, TopicQuizBuilder.build(7, family.take(4)).size)
    }

    @Test fun bestScoreIsPerTopicAndIgnoresOtherAttempts() {
        fun attempt(topic: Long?, lesson: Long?, correct: Int) = AttemptSummary(0, "", false, correct, 10, correct * 10, 0, lesson, topic)
        val best = bestPercentByTopic(listOf(attempt(1, null, 6), attempt(1, null, 9), attempt(2, null, 3), attempt(null, 5, 10)))
        assertEquals(mapOf(1L to 90, 2L to 30), best)
        val state = TopicQuizzesUiState(loading = false, topics = listOf(TopicRef(1, "Gia đình", "A1", 6), TopicRef(2, "Công việc", null, 9),
            TopicRef(3, "Du lịch", "A2", 8)), bestPercent = best)
        assertEquals(2, state.doneCount)
        assertEquals(listOf("A1", "A2", TopicQuizzesUiState.OTHER), state.groups.map { it.first })
    }

    @Test fun adminTopicWithoutWordsIsListedOnceItHasAFullQuiz() {
        fun question(topic: Long?, lesson: Long? = null, placement: Boolean = false) =
            Question(0, topic, lesson, placement, AnswerType.MULTIPLE_CHOICE, "q", null, emptyList(), null)
        val counts = questionCountByTopic(List(10) { question(16) } + List(3) { question(17) } + question(null, lesson = 4) + question(null, placement = true))
        assertEquals(mapOf(16L to 10, 17L to 3), counts)
        val topics = listOf(TopicRef(1, "Gia đình", "A1", 30), TopicRef(16, "Full", "A2", 0), TopicRef(17, "Short", "A2", 0), TopicRef(18, "Empty", "B1", 0))
        assertEquals(listOf(1L, 16L), quizTopics(topics, counts).map { it.id })
    }

    @Test fun preparerStoresQuestionsOnceAndLeavesAFullTopicAlone() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), EngMateDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val topicId = db.vocabulary().insertTopic(TopicEntity(title = "Gia đình", description = "A1"))
            val lookup = object : TopicLookup {
                override fun observeTopics() = flowOf(listOf(TopicRef(topicId, "Gia đình")))
                override suspend fun titleOf(topicId: Long) = "Gia đình"
                override suspend fun wordsOf(topicId: Long) = family
            }
            val questions = RoomQuestionRepository(db.questions(), Clock.fixed(Instant.ofEpochMilli(1), ZoneOffset.UTC))
            val preparer = RoomTopicQuestionPreparer(lookup, questions, object : com.engmate.app.core.sync.ContentSync { override fun start() = Unit })
            assertEquals(12, preparer.prepare(topicId))
            assertEquals(12, questions.questionsForTopic(topicId).size)
            // Built questions live in the negative range, so a shared question fetched under the next Room id
            // (an admin's) is a new row and cannot replace one of them.
            assertTrue(questions.questionsForTopic(topicId).all { it.id < 0 })
            val shared = questions.create(QuestionInput(topicId = topicId, answerType = AnswerType.MULTIPLE_CHOICE, content = "Shared one",
                options = listOf(OptionInput("a", true), OptionInput("b", false), OptionInput("c", false), OptionInput("d", false))))
            assertTrue(shared > 0)
            assertEquals(13, questions.questionsForTopic(topicId).size)
            questions.delete(shared)
            assertEquals("a second call adds nothing", 0, preparer.prepare(topicId))
            // An admin removing a few questions from a full topic is respected.
            questions.questionsForTopic(topicId).take(2).forEach { questions.delete(it.id) }
            assertEquals(0, preparer.prepare(topicId))
            assertEquals(10, questions.questionsForTopic(topicId).size)
        } finally { db.close() }
    }
}
