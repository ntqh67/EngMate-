package com.engmate.app.feature.quiz.presentation.topics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engmate.app.R
import com.engmate.app.core.contracts.TopicRef
import com.engmate.app.core.ui.components.*
import com.engmate.app.core.ui.theme.Spacing
import com.engmate.app.core.ui.theme.screenPadding

/** Học → Quiz: pick a vocabulary topic and take a 10-question quiz on it (SRS FR09, UC16). */
@Composable
fun TopicQuizzesScreen(viewModel: TopicQuizzesViewModel, onStart: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pad = screenPadding
    when {
        state.loading -> LoadingState(Modifier.padding(pad), rows = 5, hero = false)
        state.failed -> ErrorState("Không tải được danh sách chủ đề. Hãy mở lại ứng dụng.")
        state.topics.isEmpty() -> EmptyState("Chưa có chủ đề từ vựng", "Chủ đề sẽ xuất hiện ở đây khi từ vựng được tải xong.",
            icon = R.drawable.ic_assignment)
        else -> LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = Spacing.l, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            item(key = "progress") {
                val total = state.topics.size
                LinearProgressWithLabel(state.doneCount / total.toFloat(), "Đã làm quiz ${state.doneCount}/$total chủ đề")
            }
            item(key = "hint") {
                Text("Mỗi bài gồm 10 câu chọn nghĩa của từ, lấy ngẫu nhiên trong chủ đề.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.groups.forEach { (level, topics) ->
                item(key = "h$level") {
                    SectionHeader(if (level == TopicQuizzesUiState.OTHER) level else "Trình độ $level")
                }
                item(key = "g$level") {
                    SurfaceGroup {
                        topics.forEachIndexed { i, topic ->
                            if (i > 0) GroupDivider(72.dp)
                            TopicRow(topic, state.bestPercent[topic.id], state.questionCount[topic.id] ?: 0) { onStart(topic.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicRow(topic: TopicRef, best: Int?, questions: Int, onClick: () -> Unit) {
    ListRow(topic.title, supporting = if (topic.wordCount > 0) "${topic.wordCount} từ" else "$questions câu hỏi", onClick = onClick,
        leading = { topic.level?.let { LevelChip(it, large = true) } },
        trailing = {
            when {
                best == null -> StatusTag(ItemStatus.NEW, "Làm quiz")
                best >= 80 -> StatusTag(ItemStatus.DONE, "$best%")
                else -> StatusTag(ItemStatus.IN_PROGRESS, "$best%")
            }
        })
}
