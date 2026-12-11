package com.engmate.app.feature.progress.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engmate.app.R
import com.engmate.app.core.ui.components.*
import com.engmate.app.core.ui.theme.EngMateTheme
import com.engmate.app.core.ui.theme.Spacing
import com.engmate.app.core.ui.theme.screenPadding
import com.engmate.app.feature.progress.domain.RankedEntry

/** Weekly XP leaderboard: where you stand on top, then the top learners of the week. */
@Composable
fun LeaderboardScreen(viewModel: LeaderboardViewModel, onBack: () -> Unit, onStudy: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { AppTopBar("Bảng xếp hạng tuần", onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val data = state.data
            when {
                state.loading -> LoadingState(Modifier.padding(screenPadding), rows = 6)
                state.failed || data == null -> ErrorState("Không tải được bảng xếp hạng. Kiểm tra kết nối Internet rồi thử lại.", onRetry = viewModel::retry)
                else -> LazyColumn(contentPadding = PaddingValues(start = screenPadding, end = screenPadding, top = Spacing.s, bottom = Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    item(key = "me") {
                        HeroCard {
                            Text("Tuần ${data.week.label}", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(state.myRankLabel ?: "Chưa có hạng", style = EngMateTheme.type.stat)
                                    Text("${data.me?.entry?.xp ?: 0} XP tuần này", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            if ((data.me?.entry?.xp ?: 0L) == 0L) {
                                Text("Học hoặc làm quiz để có XP và lên bảng xếp hạng.", style = MaterialTheme.typography.bodyMedium)
                                PrimaryButton("Học ngay", onStudy, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    if (data.top.isNotEmpty()) item(key = "header") {
                        Text("Top ${data.top.size} tuần này", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = Spacing.s).semantics { heading() })
                    }
                    if (data.top.isEmpty()) item(key = "empty") {
                        EmptyState("Chưa ai có XP tuần này", "Hãy là người đầu tiên!", icon = R.drawable.ic_trophy)
                    } else item(key = "list") {
                        SurfaceGroup {
                            data.top.forEachIndexed { i, row ->
                                if (i > 0) GroupDivider(72.dp)
                                LeaderRow(row)
                            }
                        }
                    }
                    item(key = "note") {
                        Text("Bảng xếp hạng tính lại từ thứ Hai hằng tuần. XP của bạn được cập nhật khi có mạng.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderRow(row: RankedEntry) {
    val colors = MaterialTheme.colorScheme
    val name = if (row.isMe) "${row.entry.name} (bạn)" else row.entry.name
    Row(
        Modifier.fillMaxWidth().background(if (row.isMe) colors.primaryContainer else colors.surface)
            .heightIn(min = 64.dp).padding(horizontal = Spacing.l, vertical = Spacing.s)
            .clearAndSetSemantics { contentDescription = "Hạng ${row.rank}, $name, ${row.entry.xp} XP" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(Modifier.size(40.dp).background(if (row.rank <= 3) EngMateTheme.brand.accent else colors.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center) {
            Text("${row.rank}", style = MaterialTheme.typography.titleMedium,
                color = if (row.rank <= 3) EngMateTheme.brand.onAccent else colors.onSurfaceVariant)
        }
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            color = if (row.isMe) colors.onPrimaryContainer else colors.onSurface)
        XpChip(row.entry.xp)
    }
}
