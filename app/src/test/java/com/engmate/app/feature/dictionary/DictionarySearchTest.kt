package com.engmate.app.feature.dictionary

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.engmate.app.core.database.EngMateDatabase
import com.engmate.app.feature.dictionary.data.ApiDictionaryRepository
import com.engmate.app.feature.dictionary.data.remote.DictionaryApi
import com.engmate.app.feature.dictionary.data.remote.EntryDto
import com.engmate.app.feature.dictionary.data.WordList
import com.engmate.app.feature.dictionary.domain.LookupResult
import com.engmate.app.feature.dictionary.domain.SpellSuggester
import com.engmate.app.feature.home.presentation.SearchState
import com.engmate.app.feature.home.presentation.searchFlow
import com.engmate.app.feature.vocabulary.data.RoomWordRepository
import com.engmate.app.feature.vocabulary.data.local.WordEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** ApiDictionaryRepository and the Home search flow against a fake API and an in-memory database. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class DictionarySearchTest {
    private lateinit var db: EngMateDatabase
    private lateinit var words: RoomWordRepository

    /** Serves saved real responses; anything else is a 404. [failure] simulates no network. */
    private class FakeApi(var failure: Exception? = null, var status: Int? = null) : DictionaryApi {
        val calls = mutableListOf<String>()
        override suspend fun entries(word: String): Response<List<EntryDto>> {
            calls += word
            failure?.let { throw it }
            status?.let { return Response.error(it, "".toResponseBody(null)) }
            val file = javaClass.classLoader!!.getResource("dictionary/${word.replace(' ', '_')}.json")
                ?: return Response.error(404, """{"title":"No Definitions Found"}""".toResponseBody(null))
            return Response.success(Gson().fromJson(file.readText(), object : TypeToken<List<EntryDto>>() {}.type))
        }
    }

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), EngMateDatabase::class.java)
            .allowMainThreadQueries().build()
        words = RoomWordRepository(db.vocabulary(), Clock.systemUTC())
    }
    @After fun close() = db.close()

    @Test fun savedWordIsCachedAndNextLookupStaysOffline() = runBlocking<Unit> {
        val api = FakeApi()
        val dictionary = ApiDictionaryRepository(api, words)
        val first = dictionary.lookup("  Hello ", save = true) as LookupResult.Found
        assertEquals("hello", first.word.word)
        assertTrue(first.word.isCached)
        assertEquals(listOf("hello"), api.calls)

        api.failure = IOException("offline")
        val second = dictionary.lookup("HELLO") as LookupResult.Found
        assertEquals(first.word.id, second.word.id)
        assertEquals("cached word needs no network", 1, api.calls.size)
    }

    @Test fun lookupWithoutSavingShowsTheWordButStoresNothing() = runBlocking<Unit> {
        val api = FakeApi()
        val dictionary = ApiDictionaryRepository(api, words)
        val hit = dictionary.lookup("hello") as LookupResult.Found
        assertEquals("hello", hit.word.word)
        assertEquals("not saved, so no database id", 0L, hit.word.id)
        assertFalse(hit.word.isCached)
        assertTrue("nothing written to the device", words.search("hello").isEmpty())

        dictionary.lookup("hello")
        assertEquals("an unsaved word is fetched again", 2, api.calls.size)
    }

    @Test fun singleLetterNeverGoesOnline() = runBlocking<Unit> {
        val api = FakeApi()
        assertEquals(LookupResult.NotFound, ApiDictionaryRepository(api, words).lookup("a"))
        assertTrue(api.calls.isEmpty())
    }

    @Test fun notFoundOfflineAndServerErrorsAreReported() = runBlocking<Unit> {
        val api = FakeApi()
        val dictionary = ApiDictionaryRepository(api, words)
        assertEquals(LookupResult.NotFound, dictionary.lookup("helo"))
        api.failure = IOException("no network")
        assertEquals(LookupResult.Offline, dictionary.lookup("nuance"))
        api.failure = null; api.status = 500
        assertEquals(LookupResult.Failed, dictionary.lookup("nuance"))
        assertTrue("nothing was cached", words.search("nuance").isEmpty() && words.search("helo").isEmpty())
    }

    @Test fun inputThatIsNotAWordNeverGoesOnline() = runBlocking<Unit> {
        val api = FakeApi()
        val dictionary = ApiDictionaryRepository(api, words)
        listOf("%", "chăm chỉ", "123", "a".repeat(60)).forEach { assertEquals(it, LookupResult.NotFound, dictionary.lookup(it)) }
        assertTrue(api.calls.isEmpty())
    }

    private val list = WordList.parse(sequenceOf("bean\t35", "beautiful\t10", "beauty\t20", "hello\t10", "help\t10", "hell\t35", "receive\t10"))
    private val noSpell = SpellSuggester { emptyList() }

    @Test fun typingShowsSavedWordsThenListSuggestionsWithoutGoingOnline() = runBlocking<Unit> {
        db.vocabulary().insertWord(WordEntity(word = "beauty", meaningEn = "the quality of being pleasing"))
        val states = searchFlow("bea", words, { list }, noSpell).toList()
        assertEquals(1, states.size)
        assertEquals(listOf("beauty"), states[0].results.map { it.word })
        assertEquals("saved word is not repeated; most common first", listOf("beautiful", "bean"), states[0].suggestions)
        assertNull(states[0].notice)
        assertEquals("beauty", states[0].first)
    }

    @Test fun typoOffersSpellCheckerFixesFirstThenTheWordList() = runBlocking<Unit> {
        val spell = SpellSuggester { listOf("Hello", "halo") }
        val states = searchFlow("helo", words, { list }, spell).toList()
        assertTrue("shows progress while the spell checker answers", states.first().searching)
        val done = states.last()
        assertEquals(listOf("hello", "halo", "help", "hell"), done.didYouMean)
        assertNull(done.notice)
        assertEquals("hello", done.first)

        val offline = searchFlow("recieve", words, { list }, noSpell).toList().last()
        assertEquals("the word list fixes typos when the phone has no spell checker", listOf("receive"), offline.didYouMean)
    }

    @Test fun phrasesNothingFoundAndBlankInput() = runBlocking<Unit> {
        assertEquals(listOf("look up"), searchFlow("look up", words, { list }, noSpell).toList().last().suggestions)
        assertEquals("Không tìm thấy “zzqx”.", searchFlow("zzqx", words, { list }, noSpell).toList().last().notice)
        assertEquals("not a word: no spell checker call", "Không tìm thấy “123”.",
            searchFlow("123", words, { list }, { error("must not be called") }).toList().last().notice)
        assertEquals(listOf(SearchState("  ")), searchFlow("  ", words, { list }, noSpell).toList())
        assertEquals("search still works if the word list cannot load", listOf("hello"),
            searchFlow("helo", words, { null }, { listOf("hello") }).toList().last().didYouMean)
    }
}
