package com.engmate.app.feature.dictionary.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

/**
 * The bundled English word list (assets/english_words.txt, from SCOWL levels 10–50; see licenses/SCOWL-Copyright.txt).
 * Each line is "word<TAB>level", sorted by word; a lower level means a more common word.
 * Gives instant autocomplete and offline spelling fixes, so typing never needs the network.
 */
class WordList(private val words: Array<String>, private val levels: ByteArray) {
    val size get() = words.size

    fun contains(word: String) = words.binarySearch(word) >= 0

    /** Words starting with [prefix], most common first, then shortest. */
    fun startingWith(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val from = lowerBound(prefix)
        var to = from
        while (to < words.size && words[to].startsWith(prefix)) to++
        return (from until to).sortedWith(compareBy({ levels[it] }, { words[it].length }, { words[it] })).take(limit).map { words[it] }
    }

    /**
     * Likely intended words for a typo: same first letter, at most 1 change for short words and 2 otherwise
     * (insert, delete, replace), closest first, then most common.
     */
    fun closeTo(typo: String, limit: Int): List<String> {
        if (typo.length < 2) return emptyList()
        val maxEdits = if (typo.length <= 4) 1 else 2
        val first = typo.substring(0, 1)
        val from = lowerBound(first)
        val found = ArrayList<Pair<Int, Int>>() // distance to index
        var i = from
        while (i < words.size && words[i].startsWith(first)) {
            val w = words[i]
            if (abs(w.length - typo.length) <= maxEdits && w != typo) {
                val d = editDistance(typo, w, maxEdits)
                if (d <= maxEdits) found += d to i
            }
            i++
        }
        return found.sortedWith(compareBy({ it.first }, { levels[it.second] }, { words[it.second].length })).take(limit).map { words[it.second] }
    }

    private fun lowerBound(key: String): Int {
        var lo = 0; var hi = words.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (words[mid] < key) lo = mid + 1 else hi = mid }
        return lo
    }

    companion object {
        fun parse(lines: Sequence<String>): WordList {
            val words = ArrayList<String>(64_000)
            val levels = ArrayList<Byte>(64_000)
            lines.forEach { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) { words += line.substring(0, tab); levels += line.substring(tab + 1).toByte() }
            }
            return WordList(words.toTypedArray(), levels.toByteArray())
        }

        /**
         * Edit distance where swapping two neighbouring letters counts as one change ("recieve" → "receive"),
         * the most common typo; stops early once it must exceed [max].
         */
        internal fun editDistance(a: String, b: String, max: Int): Int {
            var before = IntArray(b.length + 1)
            var prev = IntArray(b.length + 1) { it }
            var cur = IntArray(b.length + 1)
            for (i in 1..a.length) {
                cur[0] = i
                var rowMin = cur[0]
                for (j in 1..b.length) {
                    var d = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d = min(d, before[j - 2] + 1)
                    cur[j] = d
                    rowMin = min(rowMin, d)
                }
                if (rowMin > max) return max + 1
                val t = before; before = prev; prev = cur; cur = t
            }
            return prev[b.length]
        }
    }
}

/** Loads [WordList] once, off the main thread, the first time search needs it. */
@Singleton
class WordListSource @Inject constructor(@ApplicationContext private val context: Context) {
    private val mutex = Mutex()
    @Volatile private var loaded: WordList? = null

    suspend fun get(): WordList = loaded ?: mutex.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            context.assets.open(ASSET).bufferedReader().useLines { WordList.parse(it) }
        }.also { loaded = it }
    }

    private companion object { const val ASSET = "english_words.txt" }
}
