package com.engmate.app.feature.auth.presentation.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.engmate.app.R
import com.engmate.app.core.ui.components.ButtonPair
import com.engmate.app.core.ui.components.PrimaryButton
import com.engmate.app.core.ui.components.StickyBottomBar
import com.engmate.app.core.ui.theme.Spacing
import com.engmate.app.core.ui.theme.rememberReduceMotion
import com.engmate.app.core.ui.theme.screenPadding
import kotlinx.coroutines.launch

internal data class OnboardingPage(@DrawableRes val icon: Int, val title: String, val body: String)

internal val onboardingPages = listOf(
    OnboardingPage(R.drawable.ic_book, "Học từ vựng và ngữ pháp",
        "Từ vựng theo chủ đề có phát âm, bài ngữ pháp A1–B2 kèm bài tập, ôn lại bằng flashcard."),
    OnboardingPage(R.drawable.ic_target, "Làm quiz và luyện nói",
        "Kiểm tra trình độ 15 câu, quiz theo chủ đề có giải thích từng câu, luyện phát âm và xem % khớp."),
    OnboardingPage(R.drawable.ic_trophy, "Giữ nhịp học mỗi ngày",
        "Đặt mục tiêu phút mỗi ngày, nhận nhắc học, giữ chuỗi ngày học và so XP trên bảng xếp hạng tuần."),
)

/**
 * First-run intro (shown once per device). [onFinish] gets true when the learner chose "Đăng nhập",
 * false for "Dùng thử" or "Bỏ qua".
 */
@Composable
fun OnboardingScreen(onFinish: (signIn: Boolean) -> Unit) {
    val pager = rememberPagerState { onboardingPages.size }
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val last = pager.currentPage == onboardingPages.lastIndex
    Scaffold(
        bottomBar = {
            StickyBottomBar {
                PageDots(pager.currentPage, onboardingPages.size, reduceMotion)
                if (last) ButtonPair("Dùng thử", { onFinish(false) }, "Đăng nhập", { onFinish(true) })
                else PrimaryButton("Tiếp", {
                    scope.launch { if (reduceMotion) pager.scrollToPage(pager.currentPage + 1) else pager.animateScrollToPage(pager.currentPage + 1) }
                }, Modifier.fillMaxWidth())
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.s).heightIn(min = Spacing.touch), contentAlignment = Alignment.CenterEnd) {
                if (!last) TextButton(onClick = { onFinish(false) }) { Text("Bỏ qua") }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { index -> Page(onboardingPages[index]) }
        }
    }
}

@Composable
private fun Page(page: OnboardingPage) {
    Column(Modifier.fillMaxSize().padding(horizontal = screenPadding), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically)) {
        Box(Modifier.size(160.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(page.icon), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(page.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.l).semantics { heading() })
        Text(page.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PageDots(current: Int, count: Int, reduceMotion: Boolean) {
    Row(Modifier.fillMaxWidth().padding(bottom = Spacing.s).clearAndSetSemantics { contentDescription = "Trang ${current + 1} trên $count" },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally)) {
        repeat(count) { i ->
            val target = if (i == current) 24.dp else 8.dp
            val width by animateDpAsState(target, label = "dot")
            Box(Modifier.height(8.dp).width(if (reduceMotion) target else width)
                .background(if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        }
    }
}
