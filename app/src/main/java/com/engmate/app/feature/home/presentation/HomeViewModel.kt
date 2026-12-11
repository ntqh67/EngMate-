package com.engmate.app.feature.home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.grammar.domain.GrammarLesson
import com.engmate.app.feature.grammar.domain.GrammarRepository
import com.engmate.app.feature.profile.domain.ProfileRepository
import com.engmate.app.feature.profile.domain.UserProfile
import com.engmate.app.feature.quiz.domain.AttemptSummary
import com.engmate.app.feature.quiz.domain.QuizAttemptRepository
import com.engmate.app.feature.dictionary.data.WordList
import com.engmate.app.feature.dictionary.data.WordListSource
import com.engmate.app.feature.dictionary.domain.DictionaryRepository
import com.engmate.app.feature.dictionary.domain.SpellSuggester
import com.engmate.app.feature.vocabulary.domain.Word
import com.engmate.app.feature.vocabulary.domain.WordKey
import com.engmate.app.feature.vocabulary.domain.WordRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.engmate.app.core.database.ActivityType
import com.engmate.app.feature.flashcard.domain.ReviewRepository
import com.engmate.app.feature.progress.data.local.DailyStudyStatEntity
import com.engmate.app.feature.progress.data.local.LearningActivityEntity
import com.engmate.app.feature.progress.data.local.StudyDao
import com.engmate.app.feature.progress.presentation.calculateProgress
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Everything the home dashboard shows. Display-only: every field comes from an existing repository or DAO read.
 * [dueCount] is null when the review count could not be read, so the card hides instead of showing 0.
 */
data class HomeUiState(
    val profile: UserProfile? = null,
    val lessons: List<GrammarLesson> = emptyList(),
    val attempts: List<AttemptSummary> = emptyList(),
    val failed: Boolean = false,
    val loading: Boolean = false,
    val signedIn: Boolean = false,
    val todayMinutes: Int = 0,
    val streak: Int = 0,
    val totalXp: Long = 0,
    val dueCount: Int? = null,
    /** Lesson of the most recent grammar study activity. */
    val lastLessonId: Long? = null,
    val hasActivity: Boolean = false,
) {
    private val ordered: List<GrammarLesson> get() = lessons.sortedBy { it.orderIndex }
    private val practised: Set<Long> get() = attempts.mapNotNull { it.lessonId }.toSet()

    /** First lesson (by order) the learner has not practised yet, else the first lesson. Matched by lessonId, not title. */
    val nextLesson: GrammarLesson? get() = ordered.firstOrNull { it.id !in practised } ?: ordered.firstOrNull()

    /** "Tiếp tục": the last opened lesson if it still exists, otherwise [nextLesson]. */
    val continueLesson: GrammarLesson? get() = lastLessonId?.let { id -> lessons.firstOrNull { it.id == id } } ?: nextLesson

    /** Best score in percent over the attempts of a lesson, or null when it was never practised. */
    fun bestPercent(lessonId: Long): Int? = attempts.filter { it.lessonId == lessonId && it.totalQuestions > 0 }
        .maxOfOrNull { Math.round(it.correctCount * 100f / it.totalQuestions) }

    val goalMinutes: Int? get() = profile?.dailyGoalMinutes?.takeIf { it > 0 }
    val goalReached: Boolean get() = goalMinutes?.let { todayMinutes >= it } == true

    /** Up to three unpractised lessons at the learner's level, not repeating the "Tiếp tục" lesson. */
    val suggestions: List<GrammarLesson> get() {
        val level = profile?.englishLevel ?: return emptyList()
        return ordered.filter { it.level == level && it.id !in practised && it.id != continueLesson?.id }.take(3)
    }

    /** Three most recent attempts. */
    val recent: List<AttemptSummary> get() = attempts.sortedByDescending { it.completedAt }.take(3)

    /** Signed in but nothing learned yet: show the welcome hero instead of empty cards. */
    val isFirstRun: Boolean get() = signedIn && !loading && attempts.isEmpty() && !hasActivity
}

/** Pure assembly of [HomeUiState] from what the repositories emit; tested without Android. */
internal fun buildHomeState(
    profile: UserProfile?,
    lessons: List<GrammarLesson>,
    attempts: List<AttemptSummary>,
    stats: List<DailyStudyStatEntity>,
    activities: List<LearningActivityEntity>,
    dueCount: Int?,
    today: LocalDate,
): HomeUiState {
    // Streak and XP use the same rules as the Tiến độ screen.
    val progress = calculateProgress(stats, 0, emptyList(), today)
    val todaySeconds = stats.firstOrNull { it.studyDate == today.toString() }?.studySeconds ?: 0
    val lastLesson = activities.filter { it.activityType == ActivityType.GRAMMAR }
        .sortedByDescending { it.occurredAt }
        .firstNotNullOfOrNull { it.sourceId?.toLongOrNull() }
    return HomeUiState(profile = profile, lessons = lessons, attempts = attempts, signedIn = true,
        todayMinutes = (todaySeconds / 60).toInt(), streak = progress.streak, totalXp = progress.xp, dueCount = dueCount,
        lastLessonId = lastLesson, hasActivity = activities.isNotEmpty() || stats.isNotEmpty())
}

/** Moves [word] to the front of the recent list without duplicates, keeping at most 8. */
internal fun recentAfterOpen(recent: List<String>, word: String): List<String> =
    (listOf(word) + recent.filterNot { it.equals(word, ignoreCase = true) }).take(8)

/**
 * [results]: saved words, shown with their meaning. [suggestions]: words from the bundled list, opened (and fetched) on tap.
 * [didYouMean]: spelling fixes when nothing matches. [notice] explains an empty result.
 */
data class SearchState(
    val query: String = "",
    val results: List<Word> = emptyList(),
    val searching: Boolean = false,
    val notice: String? = null,
    val suggestions: List<String> = emptyList(),
    val didYouMean: List<String> = emptyList(),
) {
    /** What the keyboard's search key opens: the first thing shown. */
    val first: String? get() = results.firstOrNull()?.word ?: suggestions.firstOrNull() ?: didYouMean.firstOrNull()
}

/**
 * Typing never calls dictionaryapi.dev: saved words and the bundled word list answer instantly,
 * and the phone's spell checker (then the word list) suggests fixes when nothing matches.
 * A word is fetched only when the learner opens it (word detail saves it).
 */
internal fun searchFlow(q: String, words: WordRepository, wordList: suspend () -> WordList?, spell: SpellSuggester): Flow<SearchState> = flow {
    val key = WordKey.of(q)
    if (key.isEmpty()) { emit(SearchState(q)); return@flow }
    val local = runCatching { words.search(key) }.getOrDefault(emptyList())
    val list = runCatching { wordList() }.getOrNull()
    val saved = local.map { it.word }.toSet()
    var suggestions = list?.startingWith(key, MAX_SUGGESTIONS + saved.size).orEmpty().filter { it !in saved }.take(MAX_SUGGESTIONS)
    // Phrases ("look up") are not in a single-word list: offer the typed text itself.
    if (' ' in key && key !in saved && DictionaryRepository.canLookup(key)) suggestions = listOf(key) + suggestions
    if (local.isNotEmpty() || suggestions.isNotEmpty() || !DictionaryRepository.canLookup(key)) {
        emit(SearchState(q, local, suggestions = suggestions,
            notice = if (local.isEmpty() && suggestions.isEmpty()) "Không tìm thấy “$key”." else null))
        return@flow
    }
    emit(SearchState(q, searching = true))
    val fixes = (spell.suggest(key) + list?.closeTo(key, MAX_SUGGESTIONS).orEmpty())
        .map(WordKey::of).filter { it != key && DictionaryRepository.canLookup(it) }.distinct().take(MAX_SUGGESTIONS)
    emit(SearchState(q, didYouMean = fixes, notice = if (fixes.isEmpty()) "Không tìm thấy “$key”." else null))
}

private const val MAX_SUGGESTIONS = 6

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    session: UserSession,
    profiles: ProfileRepository,
    attempts: QuizAttemptRepository,
    grammar: GrammarRepository,
    private val words: WordRepository,
    private val wordList: WordListSource,
    private val spell: SpellSuggester,
    study: StudyDao,
    reviews: ReviewRepository,
    clock: Clock,
) : ViewModel() {
    val state: StateFlow<HomeUiState> = session.user.flatMapLatest { user ->
        if (user == null) grammar.observeLessons().map { HomeUiState(lessons = it) }
        else {
            val uid = user.uid
            val core = combine(profiles.observe(uid), attempts.observeHistory(uid), grammar.observeLessons()) { p, a, l -> Triple(p, a, l) }
            // Progress inputs are optional: a failure hides their blocks instead of failing the whole screen.
            val stats = study.observeAllStats(uid).catch { emit(emptyList()) }
            val activities = study.observeActivities(uid, "0000-01-01", "9999-12-31").catch { emit(emptyList()) }
            val due = reviews.observeDueCount(uid).map<Int, Int?> { it }.catch { emit(null) }
            combine(core, stats, activities, due) { (p, a, l), s, act, d ->
                val today = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
                buildHomeState(p, l, a, s, act, d, today)
            }
        }
    }.catch { emit(HomeUiState(failed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(loading = true))

    private val query = MutableStateFlow("")

    // Short debounce: lookups are local; it only spares the spell checker a call per keystroke.
    val search: StateFlow<SearchState> = query.debounce(200).flatMapLatest { q -> searchFlow(q, words, wordList::get, spell) }
        .combine(query) { found, typed ->
        // Typing shows "searching" until the debounced result for the same text arrives.
        if (found.query == typed) found else found.copy(query = typed, searching = typed.isNotBlank())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState())

    fun onQueryChange(value: String) { query.value = value.take(50) }

    private val _recent = MutableStateFlow<List<String>>(emptyList())
    /** Words opened from search in this session, newest first; kept in memory only. */
    val recentSearches: StateFlow<List<String>> = _recent.asStateFlow()

    /** Remembers [word] as a recent search and opens it; the word detail screen saves an API hit on the device. */
    fun open(word: String, onReady: (String) -> Unit) {
        _recent.update { recentAfterOpen(it, word) }
        onReady(word)
    }
}
