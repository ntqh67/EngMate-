package com.engmate.app.feature.quiz.domain

import com.engmate.app.core.contracts.TopicWordRef
import kotlin.random.Random

/**
 * Builds the multiple-choice questions of a vocabulary topic quiz (UC16) from the topic's words.
 * Each word gives two questions, English → Vietnamese and Vietnamese → English; the three wrong options are other
 * words of the same topic. The result is the same for the same words, so building twice adds nothing new.
 */
object TopicQuizBuilder {
    private const val WRONG_OPTIONS = QuestionValidator.MULTIPLE_CHOICE_OPTIONS - 1
    /** UC16: a topic needs at least this many questions; a quiz takes this many at random. */
    const val MIN_QUESTIONS = 10

    fun meaningQuestion(word: String) = "“$word” nghĩa là gì?"
    fun wordQuestion(meaning: String) = "Từ tiếng Anh nào có nghĩa “$meaning”?"

    fun build(topicId: Long, words: List<TopicWordRef>): List<QuestionInput> {
        // One entry per English word and per meaning, so no question has two right answers.
        val usable = words.map { it.copy(word = it.word.trim(), meaningVi = it.meaningVi.trim()) }
            .filter { it.word.isNotEmpty() && it.meaningVi.isNotEmpty() }
            .distinctBy { it.word.lowercase() }.distinctBy { it.meaningVi.lowercase() }
        if (usable.size <= WRONG_OPTIONS) return emptyList()
        return usable.flatMapIndexed { index, w ->
            val others = usable.filterIndexed { i, _ -> i != index }
            val random = Random(w.word.lowercase().hashCode())
            val wrong = others.shuffled(random).take(WRONG_OPTIONS)
            val pos = w.partOfSpeech?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            val explanation = "“${w.word}”$pos nghĩa là “${w.meaningVi}”."
            listOf(
                question(topicId, meaningQuestion(w.word), w.meaningVi, wrong.map { it.meaningVi }, explanation, random),
                question(topicId, wordQuestion(w.meaningVi), w.word, wrong.map { it.word }, explanation, random),
            )
        }.filter { QuestionValidator.errors(it).isEmpty() }
    }

    private fun question(topicId: Long, content: String, right: String, wrong: List<String>, explanation: String, random: Random) =
        QuestionInput(
            topicId = topicId, answerType = AnswerType.MULTIPLE_CHOICE, content = content, explanation = explanation,
            options = (wrong.map { OptionInput(it, false) } + OptionInput(right, true)).shuffled(random),
        )
}

/** Makes sure a vocabulary topic has questions before its quiz starts. */
interface TopicQuestionPreparer {
    /** Adds the built questions the topic does not have yet; returns how many were added. */
    suspend fun prepare(topicId: Long): Int
}
