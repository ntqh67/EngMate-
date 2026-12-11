package com.engmate.app.feature.vocabulary

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.engmate.app.core.database.EngMateDatabase
import com.engmate.app.core.ui.theme.EngMateTheme
import com.engmate.app.feature.auth.domain.SessionUser
import com.engmate.app.feature.auth.domain.UserSession
import com.engmate.app.feature.dictionary.domain.DictionaryRepository
import com.engmate.app.feature.dictionary.domain.LookupResult
import com.engmate.app.feature.flashcard.data.RoomReviewRepository
import com.engmate.app.feature.flashcard.presentation.review.FlashcardScreen
import com.engmate.app.feature.flashcard.presentation.review.FlashcardViewModel
import com.engmate.app.feature.home.presentation.SearchContent
import com.engmate.app.feature.home.presentation.SearchState
import com.engmate.app.feature.notebook.data.RoomHandbookRepository
import com.engmate.app.feature.notebook.data.RoomWordNoteRepository
import com.engmate.app.feature.notebook.presentation.NotebookScreen
import com.engmate.app.feature.notebook.presentation.NotebookViewModel
import com.engmate.app.feature.profile.data.local.UserProfileEntity
import com.engmate.app.feature.vocabulary.data.RoomWordRepository
import com.engmate.app.feature.vocabulary.data.local.WordEntity
import com.engmate.app.feature.vocabulary.domain.Word
import com.engmate.app.feature.vocabulary.presentation.worddetail.WordDetailScreen
import com.engmate.app.feature.vocabulary.presentation.worddetail.WordDetailViewModel
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/**
 * The same screen tests as VocabularyScreensTest, run on the emulator so you can watch them.
 * They use a fake signed-in user and an in-memory database: no Firebase sign-in, your real data is untouched.
 * Run: ./gradlew :app:connectedLiveDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class VocabularyScreensOnDeviceTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: EngMateDatabase
    private val session = object : UserSession {
        override val user = MutableStateFlow<SessionUser?>(SessionUser("alice", "alice@example.com"))
        override val isDemo = true
    }
    private val clock = Clock.systemUTC()
    private lateinit var words: RoomWordRepository
    private lateinit var notes: RoomWordNoteRepository
    private lateinit var handbooks: RoomHandbookRepository
    private lateinit var reviews: RoomReviewRepository
    private val offlineDictionary = object : DictionaryRepository {
        override suspend fun lookup(raw: String, save: Boolean) = LookupResult.NotFound
    }

    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), EngMateDatabase::class.java)
            .allowMainThreadQueries().build()
        db.profiles().insert(UserProfileEntity("alice", "alice@example.com", "An", null, "A2", 15, 1, 1))
        listOf("nuance" to "A minor distinction.", "hello" to "A greeting.", "bank" to "A money institution.").forEach { (w, m) ->
            db.vocabulary().insertWord(WordEntity(word = w, meaningEn = m, isCached = true))
        }
        words = RoomWordRepository(db.vocabulary(), clock)
        notes = RoomWordNoteRepository(db.notebook(), db.vocabulary(), session, clock)
        handbooks = RoomHandbookRepository(db.flashcards(), db.vocabulary(), db.notebook(), session, clock)
        reviews = RoomReviewRepository(db.flashcards(), db.vocabulary(), session, clock)
    }
    @After fun close() { db.close() }

    private fun waitFor(what: () -> Boolean) = compose.waitUntil(5_000) { what() }
    // shortcut: fixed pause so a person can follow each step; drop it for CI.
    private fun pause() = Thread.sleep(800)
    private fun waitForText(text: String) = waitFor { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun dailyHandbook() = runBlocking { handbooks.create("alice", "Daily").also { h -> listOf("nuance", "hello", "bank").forEach { handbooks.addWord("alice", h, it) } } }

    @Test fun searchShowsSavedWordsSuggestionsAndDidYouMean() {
        val opened = mutableListOf<String>()
        val saved = Word(1, null, "receive", "/rɪˈsiːv/", "verb", "To get.", "nhận", null, null, null, emptyList(), emptyList(), true)
        var state by mutableStateOf(SearchState("receive", results = listOf(saved), suggestions = listOf("received")))
        compose.setContent { EngMateTheme { SearchContent(state, emptyList(), {}, {}) { opened += it } } }

        compose.onNodeWithText("nhận").assertIsDisplayed()
        compose.onNodeWithText("received").performClick(); pause()
        compose.onNodeWithText("nhận").performClick() // the saved word's row; the search box also says "receive"
        assertEquals(listOf("received", "receive"), opened)
        compose.onNodeWithText("Xem nghĩa").assertDoesNotExist()

        state = SearchState("recieve", didYouMean = listOf("receive", "relieve"))
        compose.onNodeWithTag("did_you_mean").assertIsDisplayed()
        compose.onNodeWithText("relieve").performClick(); pause()
        assertEquals("relieve", opened.last())
    }

    @Test fun wordDetailShowsTheWordAndSavesItToANewHandbook() {
        val vm = WordDetailViewModel(session, words, notes, handbooks, offlineDictionary)
        compose.setContent { EngMateTheme { WordDetailScreen(vm, "nuance", onBack = {}) } }
        waitForText("A minor distinction.")
        compose.onNodeWithText("nuance", substring = false).assertIsDisplayed()

        compose.onNodeWithText("Thêm vào Sổ tay").performClick(); pause()
        compose.onNodeWithText("Lưu “nuance” vào Sổ tay").assertIsDisplayed()
        compose.onNodeWithText("Hoặc tạo sổ tay mới").performTextInput("IELTS"); pause()
        compose.onNodeWithText("Tạo", substring = false).performClick(); pause()
        waitFor { vm.state.value.savedTitles == listOf("IELTS") }
    }

    @Test fun notebookListsHandbooksWithWordsToLearn() {
        dailyHandbook()
        val vm = NotebookViewModel(session, handbooks)
        var studied: Long? = null
        compose.setContent { EngMateTheme { NotebookScreen(vm, onStudy = { studied = it }) } }
        waitForText("3 từ · 3 cần học")

        compose.onNodeWithText("Daily").performClick(); pause()
        waitForText("Học 3 từ")
        assertTrue("never-reviewed words are tagged Mới", compose.onAllNodesWithText("Mới").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("Học 3 từ").performClick(); pause()
        assertNotNull(studied)
    }

    @Test fun flashcardShowsFourGradesWithNextReviewTimes() {
        val id = dailyHandbook()
        val vm = FlashcardViewModel(session, handbooks, words, notes, reviews)
        compose.setContent { EngMateTheme { FlashcardScreen(vm, id, onClose = {}) } }
        waitForText("1/3")

        compose.onNodeWithText("Lật thẻ", substring = false).performClick(); pause()
        listOf("Rất khó", "<10 phút", "Khó", "1 ngày", "Vừa", "3 ngày", "Dễ", "4 ngày").forEach {
            compose.onNodeWithText(it, substring = false).assertIsDisplayed()
        }
        // Rất khó puts the card back at the end of this round.
        compose.onNodeWithText("Rất khó", substring = false).performClick(); pause()
        waitForText("2/4")
    }
}
