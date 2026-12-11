package com.engmate.app.feature.dictionary

import com.engmate.app.feature.dictionary.data.WordList
import java.io.File
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test

/** The real bundled list (src/main/assets/english_words.txt): content, ranking, typo fixes and speed. */
class WordListTest {
    companion object {
        private lateinit var list: WordList
        private var loadMs = 0L

        @BeforeClass @JvmStatic fun load() {
            val start = System.nanoTime()
            list = File("src/main/assets/english_words.txt").bufferedReader().useLines { WordList.parse(it) }
            loadMs = (System.nanoTime() - start) / 1_000_000
        }
    }

    @Test fun holdsCommonModernAndBritishWordsButNotMisspellings() {
        assertTrue(list.size in 60_000..70_000)
        listOf("hello", "internet", "email", "website", "smartphone", "colour", "organise", "nuance").forEach { assertTrue(it, list.contains(it)) }
        listOf("recieve", "teh", "Hello", "").forEach { assertFalse(it, list.contains(it)) }
    }

    @Test fun prefixSuggestionsAreCommonFirstAndAllMatch() {
        val bea = list.startingWith("bea", 6)
        assertEquals(6, bea.size)
        assertTrue(bea.all { it.startsWith("bea") })
        assertTrue("very common words lead: $bea", "beautiful" in bea)
        assertTrue(list.startingWith("zzzq", 6).isEmpty())
        assertTrue(list.startingWith("", 6).isEmpty())
    }

    @Test fun typosFindTheIntendedWord() {
        assertEquals("receive", list.closeTo("recieve", 5).first())
        assertTrue(list.closeTo("helo", 5).contains("hello"))
        assertTrue(list.closeTo("beutiful", 5).contains("beautiful"))
        assertTrue("short words allow one change only", list.closeTo("teh", 5).none { WordList.editDistance("teh", it, 2) > 1 })
        assertTrue(list.closeTo("x", 5).isEmpty())
    }

    @Test fun editDistanceCountsAndStopsEarly() {
        assertEquals(0, WordList.editDistance("word", "word", 2))
        assertEquals(1, WordList.editDistance("helo", "hello", 2))
        assertEquals("a swap of neighbouring letters is one change", 1, WordList.editDistance("recieve", "receive", 2))
        assertEquals(1, WordList.editDistance("teh", "the", 2))
        assertEquals("gives up past the limit", 3, WordList.editDistance("abc", "xyzwv", 2))
    }

    @Test fun lookupsAreFastEnoughForTyping() {
        assertTrue("one-time load took $loadMs ms", loadMs < 2_000)
        val start = System.nanoTime()
        repeat(2_000) { list.startingWith(listOf("a", "be", "con", "pre", "th")[it % 5], 6) }
        repeat(200) { list.closeTo(listOf("recieve", "helo", "beutiful", "adress")[it % 4], 5) }
        val ms = (System.nanoTime() - start) / 1_000_000
        // 2,000 prefix searches + 200 typo searches: far more than any typing session.
        assertTrue("took $ms ms", ms < 3_000)
    }
}
