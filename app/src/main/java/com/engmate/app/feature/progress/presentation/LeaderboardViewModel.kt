package com.engmate.app.feature.progress.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.progress.domain.LeaderboardData
import com.engmate.app.feature.progress.domain.LeaderboardRanking
import com.engmate.app.feature.progress.domain.LeaderboardRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

data class LeaderboardUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val data: LeaderboardData? = null,
    /** Bumped by [LeaderboardViewModel.retry] to subscribe again. */
    val attempt: Int = 0,
) {
    /** "Hạng 3", "Ngoài top 50" when below everyone listed, or null without XP this week (no rank to speak of). */
    val myRankLabel: String? get() = data?.me?.takeIf { it.entry.xp > 0 }?.let { if (it.rank > LeaderboardRanking.TOP) "Ngoài top ${LeaderboardRanking.TOP}" else "Hạng ${it.rank}" }
}

/** Hồ sơ → Bảng xếp hạng tuần (SRS FR16, UC07). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LeaderboardViewModel @Inject constructor(session: UserSession, repository: LeaderboardRepository) : ViewModel() {
    private val attempt = MutableStateFlow(0)

    val state: StateFlow<LeaderboardUiState> = combine(session.user.map { it?.uid }.distinctUntilChanged(), attempt) { uid, n -> uid to n }
        .flatMapLatest { (uid, n) ->
            if (uid == null) flowOf(LeaderboardUiState(loading = false, failed = true, attempt = n))
            else repository.observe(uid).map { LeaderboardUiState(loading = false, data = it, attempt = n) }
                .onStart { emit(LeaderboardUiState(attempt = n)) }
                .catch { emit(LeaderboardUiState(loading = false, failed = true, attempt = n)) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LeaderboardUiState())

    fun retry() { attempt.value += 1 }
}
