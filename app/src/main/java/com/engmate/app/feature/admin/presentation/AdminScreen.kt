package com.engmate.app.feature.admin.presentation

import androidx.activity.compose.BackHandler
import com.engmate.app.feature.quiz.presentation.quiz.QuizViewModel.Companion.QUIZ_SIZE
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engmate.app.R
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.ui.components.*
import com.engmate.app.core.ui.theme.Spacing
import com.engmate.app.core.ui.theme.screenPadding
import com.engmate.app.feature.admin.domain.TopicField
import com.engmate.app.feature.admin.domain.TopicValidator
import com.engmate.app.feature.quiz.domain.AnswerType
import com.engmate.app.feature.quiz.domain.Question
import com.engmate.app.feature.quiz.domain.QuestionCategory
import com.engmate.app.feature.quiz.domain.QuestionField

/** Cài đặt → Quản trị nội dung (admins only): topics and quiz questions (SRS FR14, UC08, UC20). */
@Composable
fun AdminScreen(viewModel: AdminViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val questionEditor by viewModel.questionEditor.collectAsStateWithLifecycle()
    val topicEditor by viewModel.topicEditor.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    MessageEffect(state.message, snackbar, viewModel::messageShown)

    questionEditor?.let { editor ->
        BackHandler { viewModel.closeQuestion() }
        QuestionEditorScreen(editor, state, viewModel, snackbar)
        return
    }
    var section by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = { AppTopBar("Quản trị nội dung", onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> LoadingState(Modifier.padding(screenPadding), rows = 5, hero = false)
                !state.isAdmin -> EmptyState("Bạn không có quyền quản trị", "Chỉ tài khoản quản trị viên mới sửa được nội dung học.",
                    icon = R.drawable.ic_lock, action = { SecondaryButton("Quay lại", onBack) })
                else -> {
                    AppSegmentedTabs(listOf("Chủ đề", "Câu hỏi quiz"), section, { section = it }, Modifier.padding(horizontal = screenPadding))
                    if (section == 0) TopicList(state, viewModel) else QuestionList(state, viewModel)
                }
            }
        }
    }
    topicEditor?.let { TopicSheet(it, viewModel) }
}

@Composable
private fun TopicList(state: AdminUiState, vm: AdminViewModel) {
    LazyColumn(contentPadding = PaddingValues(start = screenPadding, end = screenPadding, top = Spacing.l, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        item(key = "add") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${state.topics.size} chủ đề", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TonalButton("Thêm chủ đề", vm::newTopic, icon = R.drawable.ic_add)
            }
        }
        if (state.topics.isEmpty()) item(key = "empty") {
            EmptyState("Chưa có chủ đề", "Thêm chủ đề đầu tiên để người học có từ vựng theo chủ đề.", icon = R.drawable.ic_layers)
        } else item(key = "list") {
            SurfaceGroup {
                state.topics.forEachIndexed { i, topic ->
                    if (i > 0) GroupDivider(72.dp)
                    TopicRow(topic, state.questionCount(topic.id)) { vm.editTopic(topic.id) }
                }
            }
        }
    }
}

@Composable
private fun TopicRow(topic: TopicRef, questions: Int, onClick: () -> Unit) {
    // A topic without words is quizzed from its own questions only, which takes a full quiz of them.
    val hint = if (topic.wordCount == 0 && questions < QUIZ_SIZE) " · cần $QUIZ_SIZE câu để người học làm quiz" else ""
    ListRow(topic.title, supporting = "${topic.wordCount} từ · $questions câu hỏi$hint", onClick = onClick,
        leading = { LevelChip(topic.level ?: "–", large = true) }, trailing = { RowChevron() })
}

@Composable
private fun TopicSheet(editor: TopicEditor, vm: AdminViewModel) {
    AppBottomSheet(if (editor.id == null) "Thêm chủ đề" else "Sửa chủ đề", onDismiss = vm::closeTopic) {
        Column(Modifier.padding(horizontal = screenPadding).padding(bottom = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            AdminField(editor.input.title, { vm.updateTopic(editor.input.copy(title = it)) }, "Tên chủ đề", editor.errors[TopicField.TITLE])
            Text("Trình độ", style = MaterialTheme.typography.titleSmall)
            ChipRow(TopicValidator.levels, editor.input.level.takeIf { it in TopicValidator.levels }, { it },
                { vm.updateTopic(editor.input.copy(level = it)) })
            FieldError(editor.errors[TopicField.LEVEL])
            AdminField(editor.input.category, { vm.updateTopic(editor.input.copy(category = it)) }, "Nhóm (không bắt buộc)", null)
            PrimaryButton(if (editor.id == null) "Thêm chủ đề" else "Lưu", vm::saveTopic, Modifier.fillMaxWidth(), enabled = !editor.busy)
            if (editor.id != null) DeleteButton("Xoá chủ đề", enabled = !editor.busy) { vm.askDeleteTopic(true) }
        }
    }
    if (editor.confirmDelete) ConfirmDialog("Xoá chủ đề?",
        "Câu hỏi quiz của chủ đề cũng bị xoá. Các từ vẫn còn trong từ điển nhưng không thuộc chủ đề nào.", "Xoá",
        onConfirm = vm::deleteTopic, onDismiss = { vm.askDeleteTopic(false) }, busy = editor.busy)
}

@Composable
private fun QuestionList(state: AdminUiState, vm: AdminViewModel) {
    val visible = state.visibleQuestions
    LazyColumn(contentPadding = PaddingValues(start = screenPadding, end = screenPadding, top = Spacing.l, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        item(key = "filter") { ChipRow(QuestionCategory.entries, state.category, { it.label }, vm::selectCategory) }
        item(key = "search") { AppSearchField(state.query, vm::search, "Tìm câu hỏi, chủ đề, bài học") }
        item(key = "add") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${visible.size} câu hỏi", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TonalButton("Thêm câu hỏi", vm::newQuestion, icon = R.drawable.ic_add)
            }
        }
        if (visible.isEmpty()) item(key = "empty") {
            EmptyState("Không có câu hỏi", if (state.query.isBlank()) "Thêm câu hỏi cho loại này." else "Thử từ khoá khác.",
                icon = R.drawable.ic_help)
        }
        items(visible, key = { it.id }) { q -> QuestionRow(q, state.ownerOf(q)) { vm.editQuestion(q) } }
    }
}

@Composable
private fun QuestionRow(q: Question, owner: String, onClick: () -> Unit) {
    val type = if (q.answerType == AnswerType.MULTIPLE_CHOICE) "Trắc nghiệm" else "Điền từ"
    InfoCard(onClick = onClick, contentPadding = PaddingValues(Spacing.m)) {
        Text(q.content, style = MaterialTheme.typography.titleSmall, maxLines = 2)
        Text("$owner · $type", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun QuestionEditorScreen(editor: QuestionEditor, state: AdminUiState, vm: AdminViewModel, snackbar: SnackbarHostState) {
    Scaffold(
        topBar = { AppTopBar(if (editor.id == null) "Thêm câu hỏi" else "Sửa câu hỏi", vm::closeQuestion, navigationIcon = R.drawable.ic_close,
            navigationLabel = "Đóng") {
            if (editor.id != null) TopBarAction(R.drawable.ic_delete, "Xoá câu hỏi", { vm.askDeleteQuestion(true) }, enabled = !editor.busy)
        } },
        bottomBar = { StickyBottomBar { PrimaryButton(if (editor.id == null) "Thêm câu hỏi" else "Lưu", vm::saveQuestion, Modifier.fillMaxWidth(), enabled = !editor.busy) } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = screenPadding, vertical = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Text("Thuộc", style = MaterialTheme.typography.titleSmall)
            ChipRow(QuestionCategory.entries, editor.category, { it.label }, { c -> vm.updateQuestion { it.copy(category = c) } })
            when (editor.category) {
                QuestionCategory.VOCABULARY -> Picker("Chủ đề", state.topics.map { it.id to it.title }, editor.topicId) { id -> vm.updateQuestion { it.copy(topicId = id) } }
                QuestionCategory.GRAMMAR -> Picker("Bài ngữ pháp", state.lessons.map { it.id to "${it.level} · ${it.title}" }, editor.lessonId) { id -> vm.updateQuestion { it.copy(lessonId = id) } }
                QuestionCategory.PLACEMENT -> Unit
            }
            FieldError(editor.errors[QuestionField.CATEGORY])
            AppSegmentedTabs(listOf("Trắc nghiệm", "Điền từ"), if (editor.answerType == AnswerType.MULTIPLE_CHOICE) 0 else 1,
                { vm.setAnswerType(if (it == 0) AnswerType.MULTIPLE_CHOICE else AnswerType.FILL_BLANK) })
            AdminField(editor.content, { t -> vm.updateQuestion { it.copy(content = t) } }, "Nội dung câu hỏi", editor.errors[QuestionField.CONTENT],
                singleLine = false, hint = if (editor.answerType == AnswerType.FILL_BLANK) "Dùng ___ cho chỗ trống" else null)
            if (editor.answerType == AnswerType.MULTIPLE_CHOICE) {
                Text("Đáp án (chọn đáp án đúng)", style = MaterialTheme.typography.titleSmall)
                editor.options.forEachIndexed { i, option ->
                    Row(Modifier.fillMaxWidth().selectable(i == editor.correctIndex, role = Role.RadioButton) { vm.updateQuestion { it.copy(correctIndex = i) } },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(i == editor.correctIndex, onClick = null, Modifier.padding(end = Spacing.s))
                        AdminField(option, { t -> vm.updateQuestion { e -> e.copy(options = e.options.toMutableList().also { it[i] = t }) } },
                            "Đáp án ${'A' + i}", null, Modifier.weight(1f))
                    }
                }
            } else {
                Text("Đáp án chấp nhận", style = MaterialTheme.typography.titleSmall)
                editor.options.forEachIndexed { i, option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AdminField(option, { t -> vm.updateQuestion { e -> e.copy(options = e.options.toMutableList().also { it[i] = t }) } },
                            "Đáp án ${i + 1}", null, Modifier.weight(1f))
                        if (editor.options.size > 1) IconButton(onClick = { vm.updateQuestion { e -> e.copy(options = e.options.filterIndexed { j, _ -> j != i }) } }) {
                            Icon(painterResource(R.drawable.ic_remove), "Bỏ đáp án ${i + 1}")
                        }
                    }
                }
                if (editor.options.size < MAX_ACCEPTED) SecondaryButton("Thêm đáp án", { vm.updateQuestion { it.copy(options = it.options + "") } },
                    icon = R.drawable.ic_add)
            }
            FieldError(editor.errors[QuestionField.OPTIONS])
            FieldError(editor.errors[QuestionField.CORRECT])
            AdminField(editor.explanation, { t -> vm.updateQuestion { it.copy(explanation = t) } }, "Giải thích (không bắt buộc)", null, singleLine = false)
        }
    }
    if (editor.confirmDelete) ConfirmDialog("Xoá câu hỏi?", "Câu hỏi sẽ bị xoá khỏi ngân hàng câu hỏi.", "Xoá",
        onConfirm = vm::deleteQuestion, onDismiss = { vm.askDeleteQuestion(false) }, busy = editor.busy)
}

private const val MAX_ACCEPTED = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(label: String, items: List<Pair<Long, String>>, selected: Long?, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(items.firstOrNull { it.first == selected }?.second.orEmpty(), {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable))
        ExposedDropdownMenu(open, { open = false }) {
            items.forEach { (id, title) -> DropdownMenuItem(text = { Text(title) }, onClick = { onSelect(id); open = false }) }
        }
    }
}

@Composable
private fun AdminField(value: String, onChange: (String) -> Unit, label: String, error: String?, modifier: Modifier = Modifier.fillMaxWidth(),
                       singleLine: Boolean = true, hint: String? = null) {
    OutlinedTextField(value, onChange, modifier, label = { Text(label) }, singleLine = singleLine, minLines = if (singleLine) 1 else 2,
        isError = error != null, supportingText = (error ?: hint)?.let { { Text(it) } })
}

@Composable
private fun DeleteButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
        Icon(painterResource(R.drawable.ic_delete), null, Modifier.padding(end = Spacing.s))
        Text(text)
    }
}
