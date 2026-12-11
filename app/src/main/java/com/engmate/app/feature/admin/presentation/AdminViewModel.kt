package com.engmate.app.feature.admin.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.feature.admin.domain.*
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.grammar.domain.GrammarLesson
import com.engmate.app.feature.grammar.domain.GrammarRepository
import com.engmate.app.feature.quiz.domain.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** The topic form; [id] is null for a new topic. */
data class TopicEditor(
    val id: Long? = null,
    val input: TopicInput = TopicInput(level = "A1"),
    val errors: Map<TopicField, String> = emptyMap(),
    val busy: Boolean = false,
    val confirmDelete: Boolean = false,
)

/** The question form; [id] is null for a new question. Multiple choice always has four option rows. */
data class QuestionEditor(
    val id: Long? = null,
    val category: QuestionCategory = QuestionCategory.VOCABULARY,
    val topicId: Long? = null,
    val lessonId: Long? = null,
    val answerType: AnswerType = AnswerType.MULTIPLE_CHOICE,
    val content: String = "",
    val explanation: String = "",
    val options: List<String> = List(QuestionValidator.MULTIPLE_CHOICE_OPTIONS) { "" },
    val correctIndex: Int = 0,
    val errors: Map<QuestionField, String> = emptyMap(),
    val busy: Boolean = false,
    val confirmDelete: Boolean = false,
) {
    fun toInput() = QuestionInput(
        topicId = topicId.takeIf { category == QuestionCategory.VOCABULARY },
        lessonId = lessonId.takeIf { category == QuestionCategory.GRAMMAR },
        isPlacement = category == QuestionCategory.PLACEMENT,
        answerType = answerType, content = content, explanation = explanation,
        options = when (answerType) {
            AnswerType.MULTIPLE_CHOICE -> options.mapIndexed { i, o -> OptionInput(o, i == correctIndex) }
            // Every accepted answer of a fill-in question is correct; empty rows are left out.
            AnswerType.FILL_BLANK -> options.filter { it.isNotBlank() }.map { OptionInput(it, true) }
        },
    )

    companion object {
        fun of(q: Question): QuestionEditor {
            val sorted = q.options.sortedBy { it.orderIndex }
            return QuestionEditor(
                id = q.id, category = q.category ?: QuestionCategory.VOCABULARY, topicId = q.topicId, lessonId = q.lessonId,
                answerType = q.answerType, content = q.content, explanation = q.explanation.orEmpty(),
                options = when (q.answerType) {
                    AnswerType.MULTIPLE_CHOICE -> sorted.map { it.content }
                    AnswerType.FILL_BLANK -> sorted.map { it.content }.ifEmpty { listOf("") }
                },
                correctIndex = sorted.indexOfFirst { it.isCorrect }.coerceAtLeast(0),
            )
        }
    }
}

data class AdminUiState(
    val loading: Boolean = true,
    val isAdmin: Boolean = false,
    val topics: List<TopicRef> = emptyList(),
    val lessons: List<GrammarLesson> = emptyList(),
    val questions: List<Question> = emptyList(),
    val category: QuestionCategory = QuestionCategory.VOCABULARY,
    val query: String = "",
    val message: String? = null,
) {
    /** Questions of the chosen category whose text, topic or lesson matches the search. */
    val visibleQuestions: List<Question> get() = questions.filter { it.category == category }
        .filter { query.isBlank() || it.content.contains(query.trim(), true) || ownerOf(it).contains(query.trim(), true) }

    /** The topic or lesson a question belongs to, as shown under it. */
    fun ownerOf(q: Question): String = when (q.category) {
        QuestionCategory.VOCABULARY -> topics.firstOrNull { it.id == q.topicId }?.title ?: "Chủ đề #${q.topicId}"
        QuestionCategory.GRAMMAR -> lessons.firstOrNull { it.id == q.lessonId }?.title ?: "Bài #${q.lessonId}"
        QuestionCategory.PLACEMENT -> QuestionCategory.PLACEMENT.label
        null -> ""
    }

    fun questionCount(topicId: Long) = questions.count { it.topicId == topicId }
}

/** Content management for admins (SRS FR14): vocabulary topics (UC08) and quiz questions (UC20). */
@HiltViewModel
class AdminViewModel @Inject constructor(
    session: UserSession,
    private val topics: AdminTopicRepository,
    private val questions: QuestionRepository,
    grammar: GrammarRepository,
) : ViewModel() {
    private val category = MutableStateFlow(QuestionCategory.VOCABULARY)
    private val query = MutableStateFlow("")
    private val message = MutableStateFlow<String?>(null)

    private val _topicEditor = MutableStateFlow<TopicEditor?>(null)
    val topicEditor: StateFlow<TopicEditor?> = _topicEditor.asStateFlow()
    private val _questionEditor = MutableStateFlow<QuestionEditor?>(null)
    val questionEditor: StateFlow<QuestionEditor?> = _questionEditor.asStateFlow()

    private val content = combine(topics.observeTopics(), grammar.observeLessons(), questions.observeQuestions()) { t, l, q -> Triple(t, l, q) }
    private val filters = combine(category, query, message) { c, q, m -> Triple(c, q, m) }

    val state: StateFlow<AdminUiState> = combine(session.user, content, filters) { user, (t, l, q), (c, text, m) ->
        AdminUiState(loading = false, isAdmin = user?.isAdmin == true, topics = t, lessons = l.sortedBy { it.orderIndex }, questions = q,
            category = c, query = text, message = m)
    }.catch { emit(AdminUiState(loading = false, message = "Không tải được nội dung.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminUiState())

    fun selectCategory(value: QuestionCategory) { category.value = value }
    fun search(text: String) { query.value = text }
    fun messageShown() { message.value = null }

    // ---- Topics (UC08) ----

    fun newTopic() { _topicEditor.value = TopicEditor() }

    fun editTopic(id: Long) = viewModelScope.launch {
        val input = topics.get(id) ?: return@launch run { message.value = TopicMissing().message }
        _topicEditor.value = TopicEditor(id, input)
    }

    fun updateTopic(input: TopicInput) = _topicEditor.update { it?.copy(input = input, errors = emptyMap()) }
    fun closeTopic() { _topicEditor.value = null }
    fun askDeleteTopic(ask: Boolean) = _topicEditor.update { it?.copy(confirmDelete = ask) }

    fun saveTopic() {
        val editor = _topicEditor.value ?: return
        val errors = TopicValidator.errors(editor.input)
        if (errors.isNotEmpty()) { _topicEditor.value = editor.copy(errors = errors); return }
        runTopic(editor) {
            if (editor.id == null) topics.create(editor.input) else topics.update(editor.id, editor.input)
            if (editor.id == null) "Đã thêm chủ đề" else "Đã lưu chủ đề"
        }
    }

    fun deleteTopic() {
        val editor = _topicEditor.value ?: return
        val id = editor.id ?: return
        runTopic(editor.copy(confirmDelete = false)) { topics.delete(id); "Đã xoá chủ đề" }
    }

    private fun runTopic(editor: TopicEditor, block: suspend () -> String) {
        _topicEditor.value = editor.copy(busy = true)
        viewModelScope.launch {
            try {
                message.value = block()
                _topicEditor.value = null
            } catch (c: CancellationException) { throw c } catch (e: InvalidTopic) {
                _topicEditor.value = editor.copy(errors = e.errors)
            } catch (e: Exception) {
                _topicEditor.value = editor.copy(busy = false)
                message.value = e.message ?: "Không lưu được. Vui lòng thử lại."
            }
        }
    }

    // ---- Questions (UC20) ----

    fun newQuestion() {
        val s = state.value
        _questionEditor.value = QuestionEditor(category = s.category, topicId = s.topics.firstOrNull()?.id, lessonId = s.lessons.firstOrNull()?.id)
    }

    fun editQuestion(q: Question) { _questionEditor.value = QuestionEditor.of(q) }
    fun updateQuestion(change: (QuestionEditor) -> QuestionEditor) = _questionEditor.update { it?.let(change)?.copy(errors = emptyMap()) }
    fun closeQuestion() { _questionEditor.value = null }
    fun askDeleteQuestion(ask: Boolean) = _questionEditor.update { it?.copy(confirmDelete = ask) }

    /** Switching type keeps typed answers: four rows for multiple choice, at least one for a fill-in question. */
    fun setAnswerType(type: AnswerType) = updateQuestion { e ->
        val options = when (type) {
            AnswerType.MULTIPLE_CHOICE -> (e.options + List(QuestionValidator.MULTIPLE_CHOICE_OPTIONS) { "" }).take(QuestionValidator.MULTIPLE_CHOICE_OPTIONS)
            AnswerType.FILL_BLANK -> e.options.filter { it.isNotBlank() }.ifEmpty { listOf("") }
        }
        e.copy(answerType = type, options = options, correctIndex = e.correctIndex.coerceIn(0, options.lastIndex))
    }

    fun saveQuestion() {
        val editor = _questionEditor.value ?: return
        val input = editor.toInput()
        val errors = QuestionValidator.errors(input)
        if (errors.isNotEmpty()) { _questionEditor.value = editor.copy(errors = errors); return }
        runQuestion(editor) {
            if (editor.id == null) questions.create(input) else questions.update(editor.id, input)
            if (editor.id == null) "Đã thêm câu hỏi" else "Đã lưu câu hỏi"
        }
    }

    fun deleteQuestion() {
        val editor = _questionEditor.value ?: return
        val id = editor.id ?: return
        runQuestion(editor.copy(confirmDelete = false)) { questions.delete(id); "Đã xoá câu hỏi" }
    }

    private fun runQuestion(editor: QuestionEditor, block: suspend () -> String) {
        _questionEditor.value = editor.copy(busy = true)
        viewModelScope.launch {
            try {
                message.value = block()
                _questionEditor.value = null
            } catch (c: CancellationException) { throw c } catch (e: InvalidQuestion) {
                _questionEditor.value = editor.copy(errors = e.errors)
            } catch (e: Exception) {
                _questionEditor.value = editor.copy(busy = false)
                message.value = e.message ?: "Không lưu được. Vui lòng thử lại."
            }
        }
    }
}
